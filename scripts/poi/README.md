# Offline POI database

`app/src/main/assets/poi/riosense_poi.db` (Git LFS) is built from:

- OpenStreetMap Indonesia extract (ODbL): https://download.openstreetmap.fr/extracts/asia/indonesia-latest.osm.pbf
- Overture Maps Places (CDLA-Permissive-2.0), Indonesia bbox, confidence >= 0.5
- Pertamina Siaga list (station numbers, toll/Siaga flags)

```
python osm_pois.py indonesia-latest.osm.pbf osm_pois.csv
python build_poi_db.py overture_id.parquet osm_pois.csv spbu.json riosense_poi.db
```

Attribution "© OpenStreetMap contributors · Overture Maps Foundation" must stay visible in the app.
