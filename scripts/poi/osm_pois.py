"""Extract selected POI categories from an OSM .pbf into a CSV (id,cat,name,brand,lat,lon,hours)."""
import csv
import sys

import osmium

AMENITY = {"fuel", "atm", "bank", "place_of_worship", "pharmacy", "hospital", "clinic", "restaurant",
           "cafe", "fast_food", "parking", "toilets", "charging_station", "police"}
SHOP = {"convenience", "supermarket", "car_repair", "motorcycle_repair", "tyres", "car"}


def category(tags):
    a = tags.get("amenity")
    if a in AMENITY:
        if a == "place_of_worship":
            return "mosque" if tags.get("religion") == "muslim" else "worship"
        return a
    s = tags.get("shop")
    if s in SHOP:
        return s
    if tags.get("highway") in ("rest_area", "services"):
        return "rest_area"
    if tags.get("tourism") == "hotel":
        return "hotel"
    return None


def main(src, dst):
    out = open(dst, "w", newline="")
    w = csv.writer(out)
    w.writerow(["id", "cat", "name", "brand", "lat", "lon", "hours"])
    n = 0
    fp = osmium.FileProcessor(src).with_locations().with_filter(
        osmium.filter.KeyFilter("amenity", "shop", "highway", "tourism")
    )
    for obj in fp:
        tags = obj.tags
        cat = category(tags)
        if cat is None:
            continue
        if obj.is_node():
            lat, lon = obj.location.lat, obj.location.lon
            oid = f"n{obj.id}"
        elif obj.is_way():
            pts = [(nd.location.lat, nd.location.lon) for nd in obj.nodes if nd.location.valid()]
            if not pts:
                continue
            lat = sum(p[0] for p in pts) / len(pts)
            lon = sum(p[1] for p in pts) / len(pts)
            oid = f"w{obj.id}"
        else:
            continue
        w.writerow([oid, cat, tags.get("name", ""), tags.get("brand", "") or tags.get("operator", ""),
                    f"{lat:.6f}", f"{lon:.6f}", tags.get("opening_hours", "")])
        n += 1
    out.close()
    print("rows", n)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
