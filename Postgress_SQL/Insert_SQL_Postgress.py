#!/usr/bin/env python3
"""
SQL Executor for PostgreSQL
Reads SQL file and executes all queries against a PostgreSQL database.
"""

import os
import psycopg2
import sys
from pathlib import Path


POSTGRES_CONFIG = {
    "host": os.getenv("DB_HOST", "10.100.240.34"),
    "database": os.getenv("DB_NAME", "postgres_Temp"),
    "user": os.getenv("DB_USER", "user"),
    "password": os.getenv("DB_PASSWORD", "ust_auds_2026"),
    "port": os.getenv("DB_PORT", "8000")
}


def read_sql_file(file_path):
    """Read SQL file and return content."""
    try:
        with open(file_path, 'r', encoding='utf-8') as f:
            return f.read()
    except FileNotFoundError:
        print(f"Error: SQL file not found: {file_path}")
        sys.exit(1)
    except Exception as e:
        print(f"Error reading SQL file: {e}")
        sys.exit(1)


def split_sql_statements(sql_content):
    """Split SQL content into individual statements."""
    statements = []
    current_statement = []
    in_string = False
    string_char = None
    
    for char in sql_content:
        if char in ("'", '"') and (not current_statement or current_statement[-1] != '\\'):
            if not in_string:
                in_string = True
                string_char = char
            elif char == string_char:
                in_string = False
                string_char = None
        
        current_statement.append(char)
        
        if char == ';' and not in_string:
            statement = ''.join(current_statement).strip()
            if statement:
                statements.append(statement)
            current_statement = []
    
    # Add any remaining statement
    statement = ''.join(current_statement).strip()
    if statement:
        statements.append(statement)
    
    return [s for s in statements if s]


def execute_sql(sql_file_path):
    """Connect to PostgreSQL and execute SQL statements."""
    conn = None
    try:
        # Connect to PostgreSQL
        print(f"Connecting to PostgreSQL at {POSTGRES_CONFIG['host']}:{POSTGRES_CONFIG['port']}...")
        conn = psycopg2.connect(**POSTGRES_CONFIG)
        cursor = conn.cursor()
        
        # Read SQL file
        print(f"Reading SQL file: {sql_file_path}")
        sql_content = read_sql_file(sql_file_path)
        
        # Split into statements
        statements = split_sql_statements(sql_content)
        print(f"Found {len(statements)} SQL statement(s) to execute.\n")
        
        # Execute each statement
        executed_count = 0
        for i, statement in enumerate(statements, 1):
            try:
                # Show statement preview
                preview = statement[:80].replace('\n', ' ')
                if len(statement) > 80:
                    preview += "..."
                print(f"[{i}/{len(statements)}] Executing: {preview}")
                
                cursor.execute(statement)
                conn.commit()
                executed_count += 1
                print(f"         ✓ Success")
                
            except psycopg2.Error as e:
                print(f"         ✗ Error: {e}")
                conn.rollback()
        
        cursor.close()
        print(f"\n{'='*60}")
        print(f"Execution complete: {executed_count}/{len(statements)} statements executed successfully")
        print(f"{'='*60}")
        
    except psycopg2.Error as e:
        print(f"Database connection error: {e}")
        sys.exit(1)
    except Exception as e:
        print(f"Unexpected error: {e}")
        sys.exit(1)
    finally:
        if conn:
            conn.close()
            print("Database connection closed.")


def main():
    """Main entry point."""
    if len(sys.argv) > 1:
        sql_file = sys.argv[1]
    else:
        # sql_file = r"C:\Users\239494\Desktop\S&OP\snop-phase-0\src\docs\VECV_SOP_Master_Workbook_inserts.sql"
        sql_file = r"C:\Users\239494\Downloads\snop_new\snop\backend\Postgress_SQL\vecv_snop_full_load.sql"
    
    # Verify file exists
    if not Path(sql_file).exists():
        print(f"Error: File not found: {sql_file}")
        sys.exit(1)
    
    print("PostgreSQL SQL Executor")
    print("="*60)
    print(f"SQL File: {sql_file}")
    print(f"Database: {POSTGRES_CONFIG['database']}@{POSTGRES_CONFIG['host']}:{POSTGRES_CONFIG['port']}")
    print(f"User: {POSTGRES_CONFIG['user']}")
    print("="*60)
    print()
    
    execute_sql(sql_file)


if __name__ == "__main__":
    main()


