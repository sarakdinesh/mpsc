# IR data sources and licences

The rule: only codes whose licence clearly allows bundling, with their origin recorded. No code is invented or copied from
another app. Every profile stores its dataset and source file, and every source stores its exact revision.

| Dataset | Licence | Remotes | Used |
|---|---|---|---|
| [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) | CC0-1.0, recent files only | 103 | Yes |
| [SmartIR](https://github.com/smartHomeHub/SmartIR) | MIT, © 2019 Vassilis Panos | 79 | Yes |
| [Home Assistant infrared-protocols](https://github.com/home-assistant-libs/infrared-protocols) | MIT, © 2026 Home Assistant Team | 51 | Yes |
| [irdb](https://github.com/probonopd/irdb) | Own terms, see below | about 1,000 more | **No, needs your decision** |

**Flipper-IRDB** adopted CC0 on 7 August 2025 in commit `2319685` and says earlier contributions are not covered. The
extractor includes only files added after that commit.

**MIT sources** require their copyright and licence text to stay with the data. The app shows both under Settings.

## Adding irdb

irdb would raise TV coverage from 53 to 161 remotes and from 29 to 60 brands. Its licence permits bundling in free and
paid apps if you:

1. tell the project **before using it**, by opening an issue in its repository,
2. show the notice from its licence in the app,
3. give the project up to three free copies if it asks.

Step 1 speaks for the app's publisher, so it is the publisher's to do. Suggested text:

> **Title:** Use of irdb in an Android app
>
> We plan to include irdb data in Universal Remote, an offline Android remote control app, and will show the notice required
> by the licence. Please let us know if you need anything else.

Read the current [licence](https://github.com/probonopd/irdb/blob/master/LICENSE.md) first. Then follow
[`tools/catalog/README.md`](../tools/catalog/README.md), using `extract_sources.py --with-irdb`.

## How signals are checked

The builder decodes every recording, encodes the result again and accepts it as a protocol only if both match. Of 4,873
signals, 4,178 became protocol codes, 621 stayed as raw timings and 74 were rejected as damaged or longer than Android
allows. This checks the signal format, not whether an appliance responds, so profiles stay Untested.
