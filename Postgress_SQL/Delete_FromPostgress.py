#!/usr/bin/env python3
"""
PostgreSQL Table Cleaner
Deletes all tables from the specified PostgreSQL database
EXCEPT the tables listed in TABLES_TO_KEEP.

WARNING: This operation is irreversible!
"""

import os
import sys
import psycopg2
from psycopg2 import sql

POSTGRES_CONFIG = {
    "host": os.getenv("DB_HOST", "10.100.240.34"),
    "database": os.getenv("DB_NAME", "postgres"),
    "user": os.getenv("DB_USER", "user"),
    "password": os.getenv("DB_PASSWORD", "ust_auds_2026"),
    "port": os.getenv("DB_PORT", "8000"),
}

# Tables that should NOT be deleted
TABLES_TO_KEEP = {
    "documents",
    "chunks",
    "chunks_detail",
    "field_complaint",
}


def get_all_tables(cursor):
    """Get all tables except protected tables."""
    query = """
    SELECT table_name
    FROM information_schema.tables
    WHERE table_schema = 'public'
      AND table_type = 'BASE TABLE'
    """

    cursor.execute(query)

    tables = [
        row[0]
        for row in cursor.fetchall()
        if row[0] not in TABLES_TO_KEEP
    ]

    return tables


def delete_all_tables(conn, cursor):
    """Delete all tables except protected ones."""
    try:
        tables = get_all_tables(cursor)

        print("\nTables that will be KEPT:")
        print("-" * 60)
        for table in sorted(TABLES_TO_KEEP):
            print(f"  ✓ {table}")

        if not tables:
            print("\nNo tables found to delete.")
            return 0

        print("\nTables that will be DELETED:")
        print("-" * 60)
        for table in tables:
            print(f"  - {table}")

        print("\n" + "!" * 60)
        print("WARNING: This will DELETE ALL DATA from the tables above!")
        print("Protected tables will be preserved.")
        print("This action is IRREVERSIBLE!")
        print("!" * 60)

        response = input("\nType 'DELETE' to confirm deletion: ").strip().upper()

        if response != "DELETE":
            print("Operation cancelled. No tables were deleted.")
            return 0

        print("\nDeleting tables...\n")

        deleted_count = 0

        # Execute all drops first
        for table in tables:
            cursor.execute(
                sql.SQL("DROP TABLE IF EXISTS {} CASCADE").format(
                    sql.Identifier(table)
                )
            )
            deleted_count += 1

        # Commit once
        conn.commit()

        for table in tables:
            print(f"✓ Deleted: {table}")

        print("\n" + "=" * 60)
        print(f"Successfully deleted {deleted_count}/{len(tables)} table(s)")
        print("Protected tables were NOT deleted:")
        for table in sorted(TABLES_TO_KEEP):
            print(f"  ✓ {table}")
        print("=" * 60)

        return deleted_count

    except psycopg2.Error as e:
        print(f"Database error: {e}")
        conn.rollback()
        return 0


def main():
    """Main entry point."""
    conn = None

    try:
        print("PostgreSQL Table Cleaner")
        print("=" * 60)
        print(
            f"Database: {POSTGRES_CONFIG['database']}@"
            f"{POSTGRES_CONFIG['host']}:{POSTGRES_CONFIG['port']}"
        )
        print(f"User: {POSTGRES_CONFIG['user']}")
        print("=" * 60)

        print("\nConnecting to PostgreSQL...")

        conn = psycopg2.connect(**POSTGRES_CONFIG)
        cursor = conn.cursor()

        print("✓ Connection successful")

        delete_all_tables(conn, cursor)

        cursor.close()

    except psycopg2.Error as e:
        print(f"Database connection error: {e}")
        sys.exit(1)

    except KeyboardInterrupt:
        print("\n\nOperation cancelled by user.")
        sys.exit(0)

    except Exception as e:
        print(f"Unexpected error: {e}")
        sys.exit(1)

    finally:
        if conn:
            conn.close()
            print("\nDatabase connection closed.")


if __name__ == "__main__":
    main()
