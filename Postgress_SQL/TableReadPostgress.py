#!/usr/bin/env python3
"""
SQL File Viewer
Displays the structure and content of SQL files in a readable format.
"""

import os
import re
import sys
from pathlib import Path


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


def extract_table_info(sql_content):
    """Extract table names and their column definitions."""
    tables = []
    
    # Pattern to match CREATE TABLE statements
    create_table_pattern = r'CREATE TABLE\s+"([^"]+)"\s*\((.*?)\);'
    
    matches = re.findall(create_table_pattern, sql_content, re.DOTALL | re.IGNORECASE)
    
    for table_name, columns_str in matches:
        # Extract column names
        column_pattern = r'"([^"]+)"\s+\w+'
        columns = re.findall(column_pattern, columns_str)
        
        tables.append({
            'name': table_name,
            'columns': columns,
            'column_count': len(columns)
        })
    
    return tables


def extract_insert_info(sql_content):
    """Extract INSERT statements with row counts."""
    inserts = {}
    
    # Pattern to match INSERT statements
    insert_pattern = r'INSERT INTO\s+"([^"]+)"\s*\((.*?)\)\s*VALUES(.*?);'
    
    matches = re.findall(insert_pattern, sql_content, re.DOTALL | re.IGNORECASE)
    
    for table_name, columns_str, values_str in matches:
        # Count the number of VALUE tuples (each starts with a parenthesis)
        row_count = values_str.count('(')
        
        if table_name not in inserts:
            inserts[table_name] = {
                'row_count': 0,
                'columns': []
            }
        
        # Extract column names
        columns = [col.strip() for col in columns_str.split(',')]
        inserts[table_name]['row_count'] += row_count
        inserts[table_name]['columns'] = columns
    
    return inserts


def display_file_summary(sql_file_path, sql_content):
    """Display summary of SQL file."""
    file_size = os.path.getsize(sql_file_path)
    line_count = len(sql_content.split('\n'))
    
    print("=" * 70)
    print("SQL FILE SUMMARY")
    print("=" * 70)
    print(f"File Path:    {sql_file_path}")
    print(f"File Size:    {file_size:,} bytes ({file_size / 1024:.2f} KB)")
    print(f"Line Count:   {line_count:,} lines")
    print()


def display_tables(tables, inserts):
    """Display table structure."""
    print("=" * 70)
    print("TABLES & COLUMNS")
    print("=" * 70)
    print(f"Total Tables: {len(tables)}\n")
    
    for i, table in enumerate(tables, 1):
        table_name = table['name']
        row_count = inserts.get(table_name, {}).get('row_count', 0)
        
        print(f"{i}. Table: {table_name}")
        print(f"   Columns: {table['column_count']}")
        print(f"   Rows:    {row_count}")
        print(f"   Fields:  {', '.join(table['columns'][:5])}", end="")
        
        if table['column_count'] > 5:
            print(f", ... ({table['column_count'] - 5} more)")
        else:
            print()
        print()


def display_insert_details(inserts):
    """Display INSERT statement details."""
    print("=" * 70)
    print("INSERT DATA SUMMARY")
    print("=" * 70)
    print(f"Total Tables with Data: {len(inserts)}\n")
    
    total_rows = sum(table['row_count'] for table in inserts.values())
    
    for i, (table_name, data) in enumerate(sorted(inserts.items()), 1):
        print(f"{i}. {table_name}")
        print(f"   Rows:    {data['row_count']}")
        print(f"   Columns: {data['column_count']}")
        print()
    
    print(f"Total Rows Across All Tables: {total_rows}\n")


def view_sql_file(sql_file_path):
    """Main viewer function."""
    # Verify file exists
    if not Path(sql_file_path).exists():
        print(f"Error: File not found: {sql_file_path}")
        sys.exit(1)
    
    # Read SQL content
    print("Reading SQL file...\n")
    sql_content = read_sql_file(sql_file_path)
    
    # Extract information
    tables = extract_table_info(sql_content)
    inserts = extract_insert_info(sql_content)
    
    # Display results
    display_file_summary(sql_file_path, sql_content)
    display_tables(tables, inserts)
    display_insert_details(inserts)
    
    print("=" * 70)
    print("ANALYSIS COMPLETE")
    print("=" * 70)


def main():
    """Main entry point."""
    if len(sys.argv) > 1:
        sql_file = sys.argv[1]
    else: 
        # sql_file = r"C:\Users\239494\Desktop\S&OP\snop-phase-0\src\docs\VECV_SOP_Master_Workbook_inserts.sql"
        sql_file = r"C:\Users\239494\Downloads\snop_new\snop\backend\Postgress_SQL\vecv_snop_full_load.sql"
    view_sql_file(sql_file)


if __name__ == "__main__":
    main()