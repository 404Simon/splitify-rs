#!/usr/bin/env python3
"""Import shared debts of one group from the legacy Laravel/MySQL dump into the
Rust/SQLite database.

Dry-run by default. Pass --apply to write. Stdlib only (python3 >= 3.8).

What it does:
  1. Parses the phpMyAdmin dump (users, groups, group_user, shared_debts,
     shared_debt_user, recurring_shared_debts).
  2. Maps legacy users to new users by e-mail (case-insensitive).
  3. Computes the legacy group's net balance and looks for the hand-entered
     "Migration" transaction in the new group that carried that balance over.
     Importing the debts AND keeping that transaction would count the old
     balance twice, so that transaction is deleted in the same DB transaction.
  4. Inserts the debts with their original created_at/updated_at and amount
     text, plus participants. Legacy recurring rules are linked to the new rule
     with the same name + amount when one exists (--no-link-recurring to skip).
  5. Checks that every member's balance is identical before and after.
  6. Takes an online backup (sqlite backup API) before writing.

Usage:
  python3 -I import_legacy_shared_debts.py DUMP.sql DB.sqlite            # dry run
  python3 -I import_legacy_shared_debts.py DUMP.sql DB.sqlite --apply
"""

import argparse
import re
import sqlite3
import sys
from collections import defaultdict
from datetime import datetime
from decimal import Decimal

LEGACY_TABLES = {
    "users",
    "groups",
    "group_user",
    "shared_debts",
    "shared_debt_user",
    "recurring_shared_debts",
}


# --------------------------------------------------------------------------
# Dump parsing
# --------------------------------------------------------------------------

def _parse_values(s):
    """Parse a MySQL `VALUES (...), (...)` body. Numbers with a '.' stay text
    so decimals keep their exact representation; integers become int."""
    rows, row, i, n = [], None, 0, len(s)
    while i < n:
        c = s[i]
        if row is None:
            if c == "(":
                row = []
            i += 1
            continue
        if c in " ,\n\r\t":
            i += 1
            continue
        if c == ")":
            rows.append(row)
            row = None
            i += 1
            continue
        if c == "'":
            i += 1
            buf = []
            while True:
                ch = s[i]
                if ch == "\\":
                    nxt = s[i + 1]
                    buf.append({"n": "\n", "r": "\r", "t": "\t", "0": "\0"}.get(nxt, nxt))
                    i += 2
                elif ch == "'" and s[i + 1 : i + 2] == "'":
                    buf.append("'")
                    i += 2
                elif ch == "'":
                    i += 1
                    break
                else:
                    buf.append(ch)
                    i += 1
            row.append("".join(buf))
            continue
        m = re.match(r"NULL|-?\d+(?:\.\d+)?", s[i:])
        if not m:
            raise ValueError(f"unexpected token near: {s[i:i + 40]!r}")
        tok = m.group(0)
        i += len(tok)
        if tok == "NULL":
            row.append(None)
        elif "." in tok:
            row.append(tok)
        else:
            row.append(int(tok))
    return rows


def load_dump(path):
    text = open(path, encoding="utf-8").read()
    data = defaultdict(list)
    pattern = re.compile(r"INSERT INTO `(\w+)` \(([^)]*)\) VALUES\s*(.*?);\s*\n", re.S)
    for m in pattern.finditer(text):
        table = m.group(1)
        if table not in LEGACY_TABLES:
            continue
        cols = [c.strip(" `") for c in m.group(2).split(",")]
        for values in _parse_values(m.group(3)):
            data[table].append(dict(zip(cols, values)))
    return data


# --------------------------------------------------------------------------
# Balance helpers (mirror src/features/transactions/service.rs)
# --------------------------------------------------------------------------

def balances(debts, transactions):
    """debts: iterable of (creator, amount_str, [participants]);
    transactions: iterable of (payer, recipient, amount_str).
    Returns {(a, b): Decimal} meaning a owes b (positive) – unrounded."""
    owes = defaultdict(Decimal)
    for creator, amount, participants in debts:
        if not participants:
            continue
        share = Decimal(amount) / len(participants)
        for p in participants:
            if p == creator:
                continue
            owes[(p, creator)] += share
            owes[(creator, p)] -= share
    for payer, recipient, amount in transactions:
        owes[(payer, recipient)] -= Decimal(amount)
        owes[(recipient, payer)] += Decimal(amount)
    return owes


def db_group_balances(conn, group_id):
    debts = []
    for did, creator, amount in conn.execute(
        "SELECT id, created_by, amount FROM shared_debts WHERE group_id = ?", (group_id,)
    ):
        parts = [r[0] for r in conn.execute(
            "SELECT user_id FROM shared_debt_user WHERE shared_debt_id = ?", (did,))]
        debts.append((creator, amount, parts))
    txs = list(conn.execute(
        "SELECT payer_id, recipient_id, amount FROM transactions WHERE group_id = ?", (group_id,)))
    return balances(debts, txs)


def fmt_balances(owes, names):
    lines = []
    for (a, b), v in sorted(owes.items()):
        if v > 0:
            lines.append(f"    {names.get(a, a)} owes {names.get(b, b)}: {v.quantize(Decimal('0.01'))}")
    return "\n".join(lines) or "    (all settled)"


# --------------------------------------------------------------------------
# Main
# --------------------------------------------------------------------------

def fail(msg):
    print(f"ERROR: {msg}", file=sys.stderr)
    sys.exit(1)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("dump")
    ap.add_argument("db")
    ap.add_argument("--old-group", default="WG Ultimate", help="legacy group name")
    ap.add_argument("--new-group", default="WG Ultimate", help="new group name")
    ap.add_argument("--migration-description", default="Migration",
                    help="description of the carry-over transaction to remove")
    ap.add_argument("--keep-migration-tx", action="store_true",
                    help="do not look for / delete the carry-over transaction")
    ap.add_argument("--no-link-recurring", action="store_true",
                    help="leave recurring_debt_id NULL on imported debts")
    ap.add_argument("--backup", help="backup file path (default: <db>.pre-import-<ts>.bak)")
    ap.add_argument("--apply", action="store_true", help="actually write (default: dry run)")
    args = ap.parse_args()

    legacy = load_dump(args.dump)

    # ---- legacy side ----------------------------------------------------
    old_groups = [g for g in legacy["groups"] if g["name"] == args.old_group]
    if len(old_groups) != 1:
        fail(f"expected exactly one legacy group named {args.old_group!r}, found {len(old_groups)}")
    old_gid = old_groups[0]["id"]

    old_users = {u["id"]: u for u in legacy["users"]}
    old_debts = sorted((d for d in legacy["shared_debts"] if d["group_id"] == old_gid),
                       key=lambda d: (d["created_at"] or "", d["id"]))
    old_parts = defaultdict(list)
    for r in legacy["shared_debt_user"]:
        old_parts[r["shared_debt_id"]].append(r["user_id"])
    old_recurring = {r["id"]: r for r in legacy["recurring_shared_debts"]}

    if not old_debts:
        fail("legacy group has no shared debts")

    # ---- new side -------------------------------------------------------
    conn = sqlite3.connect(args.db, timeout=30)
    conn.execute("PRAGMA foreign_keys = ON")
    conn.execute("PRAGMA busy_timeout = 30000")

    new_groups = conn.execute("SELECT id FROM groups WHERE name = ?", (args.new_group,)).fetchall()
    if len(new_groups) != 1:
        fail(f"expected exactly one new group named {args.new_group!r}, found {len(new_groups)}")
    new_gid = new_groups[0][0]

    new_users_by_email = {}
    names = {}
    for uid, username, email in conn.execute("SELECT id, username, email FROM users"):
        names[uid] = username
        if email:
            new_users_by_email[email.strip().lower()] = uid
    members = {r[0] for r in conn.execute(
        "SELECT user_id FROM group_members WHERE group_id = ?", (new_gid,))}

    # ---- user mapping ---------------------------------------------------
    involved = set()
    for d in old_debts:
        involved.add(d["created_by"])
        involved.update(old_parts[d["id"]])
    user_map = {}
    for oid in sorted(involved):
        ou = old_users.get(oid)
        if ou is None:
            fail(f"legacy user {oid} referenced but not in dump")
        nid = new_users_by_email.get(ou["email"].strip().lower())
        if nid is None:
            fail(f"legacy user {oid} ({ou['name']}) has no new account with the same e-mail")
        if nid not in members:
            fail(f"user {names[nid]} is not a member of new group {args.new_group!r}")
        user_map[oid] = nid

    print(f"Legacy group {old_gid} {args.old_group!r} -> new group {new_gid} {args.new_group!r}")
    print("User mapping (by e-mail):")
    for oid, nid in user_map.items():
        print(f"    legacy {oid} {old_users[oid]['name']!r} -> new {nid} {names[nid]!r}")

    # ---- sanity checks on legacy data ----------------------------------
    for d in old_debts:
        Decimal(d["amount"])  # raises if malformed
        if Decimal(d["amount"]) <= 0:
            fail(f"legacy debt {d['id']} has non-positive amount {d['amount']}")
        if not old_parts[d["id"]]:
            fail(f"legacy debt {d['id']} has no participants (would be ignored by balance calc)")
        if not d["created_at"]:
            fail(f"legacy debt {d['id']} has no created_at")
    single = [d for d in old_debts if len(old_parts[d["id"]]) == 1]
    if single:
        print("Note: debts with a single participant (that person owes the full amount):")
        for d in single:
            p = old_parts[d["id"]][0]
            print(f"    #{d['id']} {d['name']!r} {d['amount']} by {names[user_map[d['created_by']]]}"
                  f" -> {names[user_map[p]]}")

    last_old_ts = old_debts[-1]["created_at"]
    overlap = conn.execute(
        "SELECT COUNT(*) FROM shared_debts WHERE group_id = ? AND created_at <= ?",
        (new_gid, last_old_ts)).fetchone()[0]
    if overlap:
        fail(f"new group already has {overlap} debts created on/before {last_old_ts} "
             f"(already imported, or overlapping data) - aborting")

    # ---- recurring mapping ---------------------------------------------
    rec_map = {}
    if not args.no_link_recurring:
        for oid, r in old_recurring.items():
            if r["group_id"] != old_gid:
                continue
            hits = conn.execute(
                "SELECT id, amount FROM recurring_debts WHERE group_id = ? AND name = ?",
                (new_gid, r["name"])).fetchall()
            hits = [h for h in hits if Decimal(h[1]) == Decimal(r["amount"])]
            if len(hits) == 1:
                rec_map[oid] = hits[0][0]
                print(f"Recurring link: legacy {oid} {r['name']!r} -> new recurring_debts.id {hits[0][0]}")
            else:
                print(f"Recurring: legacy {oid} {r['name']!r} has {len(hits)} matches, imported debts stay unlinked")

    # ---- legacy balance & carry-over transaction ------------------------
    legacy_owes = balances(
        [(user_map[d["created_by"]], d["amount"], [user_map[p] for p in old_parts[d["id"]]])
         for d in old_debts], [])
    print("Legacy group balance (mapped to new users):")
    print(fmt_balances(legacy_owes, names))

    migration_tx = None
    if not args.keep_migration_tx:
        # The carry-over is a payment payer -> recipient such that applying it
        # yields the legacy balance: payer is the creditor (recipient owes payer).
        candidates = conn.execute(
            "SELECT id, payer_id, recipient_id, amount, description, created_at FROM transactions "
            "WHERE group_id = ? AND description = ?",
            (new_gid, args.migration_description)).fetchall()
        if len(candidates) != 1:
            fail(f"expected exactly one transaction with description "
                 f"{args.migration_description!r} in new group, found {len(candidates)}. "
                 f"Use --keep-migration-tx if the old balance was never carried over.")
        tid, payer, recipient, amount, desc, created = candidates[0]
        tx_owes = balances([], [(payer, recipient, amount)])
        rounded = lambda m: {k: v.quantize(Decimal("0.01")) for k, v in m.items() if v.quantize(Decimal("0.01")) != 0}
        if rounded(tx_owes) != rounded(legacy_owes):
            fail(f"transaction #{tid} ({names[payer]} -> {names[recipient]} {amount}) does not "
                 f"match the legacy balance - refusing to delete it")
        migration_tx = candidates[0]
        print(f"Carry-over transaction #{tid} {names[payer]} -> {names[recipient]} {amount} "
              f"({created}) matches the legacy balance and will be DELETED.")

    before = db_group_balances(conn, new_gid)

    # ---- write ----------------------------------------------------------
    if args.apply:
        backup_path = args.backup or f"{args.db}.pre-import-{datetime.now():%Y%m%d-%H%M%S}.bak"
        bconn = sqlite3.connect(backup_path)
        conn.backup(bconn)
        bconn.close()
        print(f"Backup written to {backup_path}")

    conn.execute("BEGIN IMMEDIATE")
    try:
        if migration_tx:
            conn.execute("DELETE FROM transactions WHERE id = ?", (migration_tx[0],))
        for d in old_debts:
            cur = conn.execute(
                "INSERT INTO shared_debts (group_id, created_by, name, amount, created_at, updated_at, recurring_debt_id) "
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
                (new_gid, user_map[d["created_by"]], d["name"], d["amount"],
                 d["created_at"], d["updated_at"] or d["created_at"],
                 rec_map.get(d["recurring_shared_debt_id"])))
            new_id = cur.lastrowid
            for p in sorted(set(old_parts[d["id"]])):
                conn.execute("INSERT INTO shared_debt_user (shared_debt_id, user_id) VALUES (?, ?)",
                             (new_id, user_map[p]))

        after = db_group_balances(conn, new_gid)
        q = lambda m: {k: v.quantize(Decimal("0.01")) for k, v in m.items() if v.quantize(Decimal("0.01")) != 0}
        print("New group balance before import:")
        print(fmt_balances(before, names))
        print("New group balance after import:")
        print(fmt_balances(after, names))
        if migration_tx and q(before) != q(after):
            raise RuntimeError("balances changed after import - rolling back")

        fk = conn.execute("PRAGMA foreign_key_check").fetchall()
        if fk:
            raise RuntimeError(f"foreign key violations: {fk}")

        n_debts = len(old_debts)
        n_parts = sum(len(set(old_parts[d['id']])) for d in old_debts)
        if args.apply:
            conn.execute("COMMIT")
            print(f"APPLIED: {n_debts} debts, {n_parts} participant rows"
                  + (f", deleted transaction #{migration_tx[0]}" if migration_tx else ""))
        else:
            conn.execute("ROLLBACK")
            print(f"DRY RUN OK: would insert {n_debts} debts, {n_parts} participant rows"
                  + (f" and delete transaction #{migration_tx[0]}" if migration_tx else "")
                  + ". Re-run with --apply.")
    except Exception as e:
        conn.execute("ROLLBACK")
        fail(str(e))
    finally:
        conn.close()


if __name__ == "__main__":
    main()
