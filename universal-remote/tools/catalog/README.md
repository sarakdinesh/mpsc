# Catalog tools

The app ships a read-only SQLite catalog, `core/database/src/main/assets/catalog.db`. It is generated, never edited by
hand:

1. `extract_sources.py` reads pinned checkouts of the source datasets and writes `work/extracted.jsonl`, applying the
   licence rules in [`docs/IR_DATA_SOURCES.md`](../../docs/IR_DATA_SOURCES.md).
2. The Kotlin `builder` canonicalises every signal with the app's own decoder, checks that the encoder reproduces it,
   maps button names, removes duplicates and writes the database using the schema exported by Room.

```bash
tools/catalog/fetch_sources.sh                                   # clones the pinned revisions into work/
python3.14 tools/catalog/extract_sources.py                      # MIT and CC0 sources only
./gradlew :core:database:kspDebugKotlin :tools:catalog:builder:run
```

`extract_sources.py --with-irdb` adds the much larger irdb dataset. Its licence requires you to notify the irdb project
**before** using it, so read `docs/IR_DATA_SOURCES.md` first.

After rebuilding, increase `CATALOG_VERSION` in `CatalogDatabase.kt` so installed apps pick up the new file.
