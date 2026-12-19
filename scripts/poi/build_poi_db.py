"""Build RioSense offline POI SQLite from Overture places + OSM extract + Pertamina Siaga list.

Usage: build_poi_db.py overture.parquet osm_pois.csv spbu.json out.db
"""
import csv
import json
import math
import re
import sqlite3
import sys
import collections

import duckdb

# Category codes shared with the app (PoiCategory in Kotlin).
FUEL, ATM, BANK, MOSQUE, PHARMACY, HOSPITAL, CLINIC, MINIMARKET, WORKSHOP, PARKING, HOTEL, POLICE, MALL, \
    EV, REST_AREA, FOOD, CAFE, SUPERMARKET, TOILET = range(1, 20)

OVERTURE_CATS = {
    "gas_station": FUEL, "atm": ATM, "bank_or_credit_union": BANK, "muslim_place_of_worship": MOSQUE,
    "pharmacy_and_drug_store": PHARMACY, "hospital": HOSPITAL, "primary_care_or_general_clinic": CLINIC,
    "convenience_store": MINIMARKET, "automotive_service": WORKSHOP, "parking": PARKING, "hotel": HOTEL,
    "police_station": POLICE, "shopping_mall": MALL, "ev_charging_station": EV, "restaurant": FOOD,
    "fast_food_restaurant": FOOD, "casual_eatery": FOOD, "cafe": CAFE, "coffee_shop": CAFE,
    "public_restroom": TOILET,
}
OSM_CATS = {
    "fuel": FUEL, "atm": ATM, "bank": BANK, "mosque": MOSQUE, "pharmacy": PHARMACY, "hospital": HOSPITAL,
    "clinic": CLINIC, "convenience": MINIMARKET, "supermarket": SUPERMARKET, "car_repair": WORKSHOP,
    "motorcycle_repair": WORKSHOP, "tyres": WORKSHOP, "parking": PARKING, "hotel": HOTEL, "police": POLICE,
    "charging_station": EV, "rest_area": REST_AREA, "restaurant": FOOD, "fast_food": FOOD, "cafe": CAFE,
    "toilets": TOILET,
}
# Same place reported twice if within this distance (m), per category.
DEDUPE_M = collections.defaultdict(lambda: 60, {FUEL: 150, HOSPITAL: 150, MALL: 200, REST_AREA: 300, PARKING: 80})

FLAG_TOLL, FLAG_SIAGA, FLAG_24H = 1, 2, 4
SRC_OSM, SRC_OVERTURE, SRC_PERTAMINA = 1, 2, 4

FUEL_BRANDS = [("pertamina", "Pertamina"), ("shell", "Shell"), ("bp", "BP"), ("vivo", "Vivo"),
               ("total", "TotalEnergies"), ("petronas", "Petronas"), ("exxon", "ExxonMobil"),
               ("mobil", "ExxonMobil"), ("akr", "BP"), ("mypertamina", "Pertamina"),
               ("pertamax", "Pertamina"), ("pertalite", "Pertamina"), ("peteramina", "Pertamina")]
GENERIC_FUEL = re.compile(r"^(spbu|pom bensin|pertamina|shell|bp|vivo|gas station|fuel|spbu pertamina)$", re.I)


def fuel_brand(*texts):
    s = " ".join(t for t in texts if t).lower()
    for key, label in FUEL_BRANDS:
        if re.search(rf"\b{key}\b", s):
            return label
    # Pertamina station numbers look like 34.123.45 / 3412345
    if re.search(r"\b\d{2}[.\s]?\d{3}[.\s]?\d{2,3}\b", s) and "spbu" in s:
        return "Pertamina"
    return ""


def dist(a, b, c, d):
    p = math.radians
    return 2 * 6371000 * math.asin(math.sqrt(
        math.sin(p(c - a) / 2) ** 2 + math.cos(p(a)) * math.cos(p(c)) * math.sin(p(d - b) / 2) ** 2))


def cell(lat, lon):
    """0.05 degree grid (~5.5 km): the app scans the 3x3 block around the car, widening as needed."""
    return int(math.floor(lat * 20)) * 10000 + int(math.floor(lon * 20))


class Store:
    def __init__(self):
        self.rows = []
        self.grid = collections.defaultdict(list)

    def find(self, cat, lat, lon, maxm):
        k = (int(lat * 200), int(lon * 200))  # 0.005 deg buckets (~550 m)
        best, bd = None, None
        for i in (-1, 0, 1):
            for j in (-1, 0, 1):
                for idx in self.grid.get((k[0] + i, k[1] + j), ()):
                    r = self.rows[idx]
                    if r["cat"] != cat:
                        continue
                    d = dist(lat, lon, r["lat"], r["lon"])
                    if d <= maxm and (bd is None or d < bd):
                        best, bd = r, d
        return best

    def add(self, r):
        self.grid[(int(r["lat"] * 200), int(r["lon"] * 200))].append(len(self.rows))
        self.rows.append(r)


def better_name(a, b):
    """Prefer a specific name over a generic one; otherwise the longer one."""
    if not a:
        return b
    if not b:
        return a
    if GENERIC_FUEL.match(a.strip()) and not GENERIC_FUEL.match(b.strip()):
        return b
    if GENERIC_FUEL.match(b.strip()) and not GENERIC_FUEL.match(a.strip()):
        return a
    return a if len(a) >= len(b) else b


def same_name(a, b):
    if not a or not b:
        return True
    na, nb = re.sub(r"[^a-z0-9]", "", a.lower()), re.sub(r"[^a-z0-9]", "", b.lower())
    return na in nb or nb in na or bool(set(a.lower().split()) & set(b.lower().split()) - {"spbu", "rs", "toko", "warung", "masjid", "atm", "bank", "apotek"})


def main(overture_path, osm_csv, spbu_json, out_db):
    store = Store()
    stats = collections.Counter()

    # 1) OSM first: precise geometry, opening_hours.
    for r in csv.DictReader(open(osm_csv)):
        cat = OSM_CATS.get(r["cat"])
        if not cat:
            continue
        lat, lon = float(r["lat"]), float(r["lon"])
        if not (-11.5 < lat < 6.5 and 94 < lon < 141.5):
            continue
        name = r["name"].strip()
        if cat != FUEL and cat != ATM and cat != PARKING and cat != TOILET and cat != EV and not name:
            continue  # unnamed shops/restaurants are useless for search
        brand = r["brand"].strip()
        if cat == FUEL:
            brand = fuel_brand(brand, name) or brand
        hours = r["hours"].strip()
        flags = FLAG_24H if hours in ("24/7", "Mo-Su 00:00-24:00") else 0
        store.add(dict(cat=cat, name=name, brand=brand, lat=lat, lon=lon, addr="", hours=hours, flags=flags,
                       src=SRC_OSM, no_spbu=""))
        stats["osm"] += 1

    # 2) Overture: add what OSM lacks, enrich names/addresses of matches.
    con = duckdb.connect()
    q = f"""SELECT name, brand, basic_category, lat, lon, addr, locality FROM '{overture_path}'
            WHERE country='ID' AND confidence >= 0.5 AND name IS NOT NULL
              AND (operating_status IS NULL OR operating_status = 'open')
              AND basic_category IN ({",".join("'" + k + "'" for k in OVERTURE_CATS)})"""
    for name, brand, bcat, lat, lon, addr, locality in con.sql(q).fetchall():
        cat = OVERTURE_CATS[bcat]
        name = (name or "").strip()
        brand = (brand or "").strip()
        if cat == FUEL:
            brand = fuel_brand(brand, name) or ""
        address = ", ".join(x for x in [(addr or "").strip(), (locality or "").strip()] if x)
        m = store.find(cat, lat, lon, DEDUPE_M[cat])
        if m is not None and same_name(m["name"], name):
            m["name"] = better_name(m["name"], name)
            m["brand"] = m["brand"] or brand
            m["addr"] = m["addr"] or address
            m["src"] |= SRC_OVERTURE
            stats["overture_merged"] += 1
            continue
        store.add(dict(cat=cat, name=name, brand=brand, lat=lat, lon=lon, addr=address, hours="", flags=0,
                       src=SRC_OVERTURE, no_spbu=""))
        stats["overture_added"] += 1

    # 3) Pertamina Siaga: station numbers, toll + 24h flags.
    seen = set()
    for x in json.load(open(spbu_json)):
        def fl(v):
            try:
                v = float(v)
            except (TypeError, ValueError):
                return None
            while abs(v) > 200:
                v /= 10
            return v
        lat, lon = fl(x.get("latitude")), fl(x.get("longitude"))
        no = (x.get("no_spbu") or "").strip()
        if lat is None or lon is None or not (-11.5 < lat < 6.5 and 94 < lon < 141.5) or no in seen:
            continue
        seen.add(no)
        pretty = f"SPBU {no[:2]}.{no[2:5]}.{no[5:]}" if len(no) >= 7 else f"SPBU {no}"
        flags = 0
        if (x.get("jalur") or "").lower().startswith("jalur tol") or "rest area" in (x.get("jalur_wilayah") or "").lower():
            flags |= FLAG_TOLL
        if x.get("layanan") == "SPBU Siaga":
            flags |= FLAG_SIAGA
        addr = ", ".join(v for v in [x.get("ket") if "Rest Area" in (x.get("ket") or "") else None, x.get("kota")] if v)
        m = store.find(FUEL, lat, lon, 200)
        if m is not None:
            if not m["name"] or GENERIC_FUEL.match(m["name"]):
                m["name"] = pretty
            m["brand"] = "Pertamina"
            m["flags"] |= flags
            m["no_spbu"] = no
            m["addr"] = m["addr"] or addr
            m["src"] |= SRC_PERTAMINA
            stats["pertamina_merged"] += 1
        else:
            store.add(dict(cat=FUEL, name=pretty, brand="Pertamina", lat=lat, lon=lon, addr=addr, hours="",
                           flags=flags, src=SRC_PERTAMINA, no_spbu=no))
            stats["pertamina_added"] += 1

    # Generic fuel names read badly ("SPBU"): use brand + locality-free label.
    labels = {ATM: "ATM", BANK: "Bank", PARKING: "Parkir", TOILET: "Toilet", EV: "SPKLU", REST_AREA: "Rest Area"}
    for r in store.rows:
        name = r["name"].strip()
        if r["cat"] == FUEL:
            if re.fullmatch(r"[\d.\s-]{6,}", name):  # bare station number "31.102.02"
                r["name"] = f"SPBU {name}"
                r["brand"] = r["brand"] or "Pertamina"
            elif not name or GENERIC_FUEL.match(name):
                r["name"] = f"SPBU {r['brand']}".strip() if r["brand"] else "SPBU"
        elif not name:
            r["name"] = " ".join(x for x in [labels.get(r["cat"], ""), r["brand"]] if x) or labels.get(r["cat"], "")
        elif r["cat"] == ATM and r["brand"] and r["brand"].lower() not in name.lower() and name.upper() == "ATM":
            r["name"] = f"ATM {r['brand']}"
    store.rows = [r for r in store.rows if r["name"]]

    db = sqlite3.connect(out_db)
    db.executescript("""
        DROP TABLE IF EXISTS poi;
        CREATE TABLE poi(
            id INTEGER PRIMARY KEY, cell INTEGER NOT NULL, cat INTEGER NOT NULL,
            name TEXT NOT NULL, brand TEXT, lat REAL NOT NULL, lon REAL NOT NULL,
            addr TEXT, hours TEXT, flags INTEGER NOT NULL DEFAULT 0, src INTEGER NOT NULL, no_spbu TEXT);
        DROP TABLE IF EXISTS meta;
        CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT);
    """)
    db.executemany(
        "INSERT INTO poi(cell,cat,name,brand,lat,lon,addr,hours,flags,src,no_spbu) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
        [(cell(r["lat"], r["lon"]), r["cat"], r["name"], r["brand"] or None,
          round(r["lat"], 5), round(r["lon"], 5), r["addr"] or None, r["hours"] or None, r["flags"], r["src"],
          r["no_spbu"] or None)
         for r in sorted(store.rows, key=lambda r: (cell(r["lat"], r["lon"]), r["cat"]))])
    db.execute("CREATE INDEX poi_cell_cat ON poi(cell, cat)")
    db.executemany("INSERT INTO meta VALUES (?,?)", [
        ("schema", "1"),
        ("attribution", "© OpenStreetMap contributors (ODbL) · Overture Maps Foundation (CDLA-Permissive-2.0) · Pertamina Siaga"),
        ("rows", str(len(store.rows))),
    ])
    db.commit()
    db.execute("VACUUM")
    db.close()
    by_cat = collections.Counter(r["cat"] for r in store.rows)
    print(dict(stats))
    print("rows", len(store.rows), "by cat", sorted(by_cat.items()))


if __name__ == "__main__":
    main(*sys.argv[1:5])
