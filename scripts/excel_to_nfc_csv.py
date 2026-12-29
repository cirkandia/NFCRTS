#!/usr/bin/env python3
"""
Generador de CSV para grabación masiva de etiquetas NFC con NFC Tools Pro
compatible con la app NFCRTS (NDEF RTD_TEXT, enteros 0..800).

Sin dependencias externas: lee archivos .xlsx (formato Office Open XML) y .csv
usando únicamente la biblioteca estándar de Python 3.

Ejemplos de uso:
    python scripts/excel_to_nfc_csv.py lista.xlsx --limit 100
    python scripts/excel_to_nfc_csv.py lista.xlsx --limit 100 --sort
    python scripts/excel_to_nfc_csv.py lista.csv --out-dir scripts/salida_nfc
"""

from __future__ import annotations

import argparse
import csv
import re
import sys
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

MIN_TAG_ID = 0
MAX_TAG_ID = 800
EXCLUDED_MARKERS = ("no tiene",)


def _col_letters_to_index(col_ref: str) -> int:
    idx = 0
    for ch in col_ref:
        if "A" <= ch <= "Z":
            idx = idx * 26 + (ord(ch) - ord("A") + 1)
    return idx - 1


def read_xlsx_rows(xlsx_path: Path, sheet_index: int = 1) -> list[tuple[int, list[str]]]:
    """Lee filas (numero_fila, [colA, colB, ...]) desde un archivo .xlsx sin openpyxl."""
    ns = {"main": "http://schemas.openxmlformats.org/spreadsheetml/2006/main"}
    with zipfile.ZipFile(xlsx_path, "r") as zf:
        shared_strings: list[str] = []
        if "xl/sharedStrings.xml" in zf.namelist():
            root_ss = ET.fromstring(zf.read("xl/sharedStrings.xml"))
            for si in root_ss.findall("main:si", ns):
                parts = [t.text or "" for t in si.findall(".//main:t", ns)]
                shared_strings.append("".join(parts))

        sheet_name = f"xl/worksheets/sheet{sheet_index}.xml"
        if sheet_name not in zf.namelist():
            available = sorted(
                n for n in zf.namelist() if n.startswith("xl/worksheets/sheet") and n.endswith(".xml")
            )
            if not available:
                raise ValueError("No se encontraron hojas dentro del archivo .xlsx")
            sheet_name = available[0]

        root_sheet = ET.fromstring(zf.read(sheet_name))
        rows: list[tuple[int, list[str]]] = []
        for row_el in root_sheet.findall(".//main:sheetData/main:row", ns):
            row_num = int(row_el.attrib.get("r", len(rows) + 1))
            values_by_col: dict[int, str] = {}
            max_col = -1
            for c_el in row_el.findall("main:c", ns):
                cell_ref = c_el.attrib.get("r", "")
                col_letters = re.match(r"([A-Z]+)", cell_ref)
                col_idx = _col_letters_to_index(col_letters.group(1)) if col_letters else (max_col + 1)
                cell_type = c_el.attrib.get("t", "")
                val = ""
                if cell_type == "s":
                    v_el = c_el.find("main:v", ns)
                    if v_el is not None and v_el.text is not None:
                        s_idx = int(v_el.text)
                        val = shared_strings[s_idx] if 0 <= s_idx < len(shared_strings) else ""
                elif cell_type == "inlineStr":
                    val = "".join(t.text or "" for t in c_el.findall(".//main:t", ns))
                else:
                    v_el = c_el.find("main:v", ns)
                    if v_el is not None and v_el.text is not None:
                        val = v_el.text
                values_by_col[col_idx] = val
                if col_idx > max_col:
                    max_col = col_idx
            if max_col >= 0:
                row_vals = [values_by_col.get(i, "") for i in range(max_col + 1)]
                rows.append((row_num, row_vals))
        return rows


def read_csv_rows(csv_path: Path) -> list[tuple[int, list[str]]]:
    rows: list[tuple[int, list[str]]] = []
    with csv_path.open("r", encoding="utf-8-sig", newline="") as f:
        sample = f.read(2048)
        f.seek(0)
        delimiter = ";" if sample.count(";") > sample.count(",") else ","
        reader = csv.reader(f, delimiter=delimiter)
        for idx, row in enumerate(reader, start=1):
            rows.append((idx, row))
    return rows


def parse_animal_entries(
    rows: list[tuple[int, list[str]]],
    id_col: int = 0,
    note_col: int = 1,
    normalize_int: bool = False,
) -> dict:
    valid: list[dict] = []
    excluded_no_tiene: list[dict] = []
    duplicates: list[dict] = []
    out_of_range: list[dict] = []
    skipped_non_numeric: list[dict] = []
    seen_ids: set[int] = set()

    for row_num, cols in rows:
        raw_id = cols[id_col].strip() if id_col < len(cols) else ""
        raw_note = cols[note_col].strip() if note_col < len(cols) else ""
        if not raw_id:
            continue

        # Ignora encabezados / titulos no numericos
        if not re.fullmatch(r"\d+(?:\.0+)?", raw_id):
            skipped_non_numeric.append({"row": row_num, "raw": raw_id, "note": raw_note})
            continue

        # Quita posible ".0" si Excel guardo entero como float
        clean_text = raw_id.split(".")[0]
        numeric_id = int(clean_text)
        output_text = str(numeric_id) if normalize_int else clean_text

        note_lower = raw_note.lower()
        if any(marker in note_lower for marker in EXCLUDED_MARKERS):
            excluded_no_tiene.append({"row": row_num, "text": output_text, "id": numeric_id, "note": raw_note})
            continue

        if not (MIN_TAG_ID <= numeric_id <= MAX_TAG_ID):
            out_of_range.append({"row": row_num, "text": output_text, "id": numeric_id})
            continue

        if numeric_id in seen_ids:
            duplicates.append({"row": row_num, "text": output_text, "id": numeric_id})
            continue

        seen_ids.add(numeric_id)
        valid.append({"row": row_num, "text": output_text, "id": numeric_id})

    return {
        "valid": valid,
        "excluded_no_tiene": excluded_no_tiene,
        "duplicates": duplicates,
        "out_of_range": out_of_range,
        "skipped_non_numeric": skipped_non_numeric,
    }


def write_nfc_tools_csv(entries: list[dict], out_path: Path, with_header: bool = False) -> None:
    out_path.parent.mkdir(parents=True, exist_ok=True)
    with out_path.open("w", encoding="utf-8", newline="\n") as f:
        if with_header:
            f.write("text\n")
        for item in entries:
            f.write(f"{item['text']}\n")


def write_summary(report: dict, out_path: Path, limit: int | None, sorted_output: bool) -> None:
    valid = report["valid"]
    excluded = report["excluded_no_tiene"]
    duplicates = report["duplicates"]
    out_of_range = report["out_of_range"]

    lines: list[str] = []
    lines.append("=== RESUMEN DE PREPARACION DE TAGS NFC (NFCRTS / NFC Tools Pro) ===")
    lines.append(f"Total validos para grabar : {len(valid)}")
    lines.append(f"Excluidos ('no tiene')    : {len(excluded)} -> {[e['text'] for e in excluded]}")
    lines.append(f"Duplicados omitidos       : {len(duplicates)} -> {[d['text'] for d in duplicates]}")
    lines.append(f"Fuera de rango (0..800)   : {len(out_of_range)} -> {[o['text'] for o in out_of_range]}")
    lines.append(f"Orden                     : {'Numerico ascendente' if sorted_output else 'Original del Excel'}")

    if limit and len(valid) > limit:
        lote1 = valid[:limit]
        pendientes = valid[limit:]
        lines.append("")
        lines.append(f"Lote 1 (primeros {limit} tags) : {lote1[0]['text']} .. {lote1[-1]['text']} ({len(lote1)} tags)")
        lines.append(f"Pendientes ({len(pendientes)} tags)      : {[p['text'] for p in pendientes]}")
    elif limit:
        lines.append(f"Limite ({limit} tags)         : Caben todos los {len(valid)} tags sin pendientes.")

    lines.append("")
    lines.append("--- Lista completa en orden de grabacion ---")
    for idx, item in enumerate(valid, start=1):
        tag_group = "LOTE 1" if (limit is None or idx <= limit) else "PENDIENTE"
        lines.append(f"{idx:03d}. [{tag_group}] ID={item['text']} (fila Excel {item['row']})")

    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Convierte un Excel (.xlsx) o .csv de animales a CSV listo para NFC Tools Pro."
    )
    parser.add_argument("input_file", type=Path, help="Ruta al archivo .xlsx o .csv de entrada")
    parser.add_argument("--out-dir", type=Path, default=Path("scripts/salida_nfc"), help="Carpeta de salida")
    parser.add_argument("--limit", type=int, default=100, help="Cantidad de tags disponibles para el Lote 1 (0 = sin dividir)")
    parser.add_argument("--sort", action="store_true", help="Ordenar globalmente de menor a mayor en vez del orden del Excel")
    parser.add_argument("--normalize-int", action="store_true", help="Quitar ceros a la izquierda (ej. '01' -> '1')")
    parser.add_argument("--with-header", action="store_true", help="Agregar encabezado 'text' en la primera fila del CSV")
    parser.add_argument("--sheet", type=int, default=1, help="Indice de hoja del Excel (1 por defecto)")
    args = parser.parse_args()

    if not args.input_file.exists():
        print(f"ERROR: No existe el archivo: {args.input_file}", file=sys.stderr)
        return 1

    suffix = args.input_file.suffix.lower()
    if suffix == ".xlsx":
        raw_rows = read_xlsx_rows(args.input_file, sheet_index=args.sheet)
    elif suffix in (".csv", ".txt"):
        raw_rows = read_csv_rows(args.input_file)
    else:
        print(f"ERROR: Formato no soportado ({suffix}). Usa .xlsx o .csv.", file=sys.stderr)
        return 1

    report = parse_animal_entries(raw_rows, normalize_int=args.normalize_int)
    valid = report["valid"]

    if args.sort:
        valid.sort(key=lambda x: x["id"])

    out_dir = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)

    all_path = out_dir / f"tags_todos_{len(valid)}.csv"
    write_nfc_tools_csv(valid, all_path, with_header=args.with_header)

    limit = args.limit if args.limit and args.limit > 0 else None
    if limit and len(valid) > limit:
        lote1_path = out_dir / f"tags_lote1_{limit}.csv"
        pending_path = out_dir / f"tags_pendientes_{len(valid) - limit}.csv"
        write_nfc_tools_csv(valid[:limit], lote1_path, with_header=args.with_header)
        write_nfc_tools_csv(valid[limit:], pending_path, with_header=args.with_header)
        print(f"Generado Lote 1 ({limit} tags)     : {lote1_path}")
        print(f"Generado Pendientes ({len(valid) - limit} tags): {pending_path}")

    summary_path = out_dir / "resumen_verificacion.txt"
    write_summary(report, summary_path, limit=limit, sorted_output=args.sort)

    print(f"Generado Completo ({len(valid)} tags) : {all_path}")
    print(f"Generado Resumen             : {summary_path}")
    print(f"Excluidos ('no tiene')       : {len(report['excluded_no_tiene'])} -> {[e['text'] for e in report['excluded_no_tiene']]}")
    print(f"Duplicados omitidos          : {len(report['duplicates'])}")
    print(f"Fuera de rango (0..800)      : {len(report['out_of_range'])}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
