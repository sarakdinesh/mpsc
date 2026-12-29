# Compatibility

## What the status labels mean

| Status | Meaning |
|---|---|
| Untested | The code came from a dataset. Nobody has confirmed it with this app. |
| Protocol verified | The signal format was checked against the protocol, but no appliance was involved. |
| Hardware tested | Sent from a real phone and received correctly by an IR receiver. |
| Device model tested | Tried by the makers of this app on that exact model. |
| User verified | You answered "Yes" to every test on your own appliance. |

**Every remote in the catalog is currently Untested.** The app changes a label only when you confirm it works, and only for
your own saved remote.

## Hardware

| Hardware | Now | Notes |
|---|---|---|
| Phone with IR blaster | Supported, not yet tried on a real phone | Some Xiaomi, Redmi, POCO and other models. The app detects it at start. |
| Phone without IR blaster | Needs a Wi-Fi IR bridge | iPhones and most Samsung, Pixel and OnePlus phones have no blaster. Software can't add one. |
| Wi-Fi IR bridge with `tasmota-ir` | Supported, not yet tried on a real bridge | Local HTTP, no internet needed |
| USB or audio-jack IR dongles | Not supported | Each brand uses its own undocumented protocol |
| Broadlink, SwitchBot and similar hubs | Not supported | Some have local protocols and could be added later |
| Wi-Fi | Supported | Android TVs and IR bridges; phone and TV must be on the same network |
| Bluetooth, NFC | Detected only | Phase 5 |

Android 8.0 (API 26) or later is required.

## Appliances

| Appliance | Infrared | Local alternative | Phase |
|---|---|---|---|
| TV | Now | Android TV and Google TV over Wi-Fi: now. Samsung, LG, Roku | 3 |
| Projector, audio, disc player, set-top box | Now | Some over Wi-Fi | 3 |
| Fan, light | Now, if it has an IR remote | Bluetooth or Matter models | 5, 6 |
| Air conditioner | Planned | Few brands offer local Wi-Fi control | 4 |
| Fridge, washer | Not possible: these have no IR receiver | Only models with a documented local interface | 6 |

Remotes that use radio (RF 433 MHz or 2.4 GHz) instead of infrared can't be replaced by a phone. Many ceiling fan and some
streaming-stick remotes work this way.

## Communication protocols

| Protocol | For | State | What limits it |
|---|---|---|---|
| Built-in infrared | IR appliances | Built | Needs a phone with a blaster; one-way |
| Tasmota HTTP | Wi-Fi IR bridge | Built | One-way beyond the bridge |
| Android TV Remote v2 | Android TV and Google TV of any brand, including many Sony, TCL, Xiaomi, Thomson and Philips TVs | Built, not yet tried on a real TV | Undocumented by Google; pairing with a code on the TV |
| Samsung Tizen WebSocket | Samsung smart TVs from about 2016 | Phase 3 | Must be allowed on the TV; varies by year |
| LG webOS SSAP | LG smart TVs from about 2014 | Phase 3 | Must be allowed on the TV |
| Roku ECP | Roku players and TVs | Phase 3 | Documented; newer Roku software can restrict it in settings |
| mDNS and a port check | Finding Android TVs | Built | Many routers lose mDNS, so the app also checks each nearby address for port 6466. Guest Wi-Fi can block both |
| SSDP | Finding other TVs | Phase 3 | Guest Wi-Fi and some routers block it |
| Fire TV | Fire TV devices | To be assessed | No official local remote protocol |
| Bluetooth HID, BLE | Boxes and lights | Phase 5 | Some phones block HID; BLE lights differ per maker |
| NFC tags | Open a saved remote | Phase 5 | Needs a phone with NFC |
| Matter, MQTT | Smart home devices | Phase 6 | MQTT needs a broker at home |
| HDMI-CEC | None directly | Not possible | Phones can't send it |

The planned rows come from general knowledge of these protocols and must be confirmed on real devices when built.

## IR protocols

| Protocol | Send | Recognise |
|---|---|---|
| NEC, extended NEC, NEC42, extended NEC42 | Yes | Yes |
| Samsung32 | Yes | Yes |
| Sony SIRC 12, 15 and 20 bit | Yes | Yes |
| RC5, RC5X, RC6 (mode 0) | Yes, with toggle bit | Yes |
| Kaseikyo (Panasonic family) | Yes | Yes |
| Sharp, Denon, JVC, Pioneer, RCA | Yes | Yes |
| Anything else | As raw timings | Kept as raw timings |
| AC protocols | No (phase 4) | No |

Files: Flipper `.ir` import. The libraries also read and write Pronto hex, which isn't offered in the app yet.

The encoders and decoders are tested against each other and against 45 published reference captures. Android limits one
transmission to 2 seconds; the app refuses longer signals.

## Brands in the catalog

233 remotes, 110 brands.

| Category | Remotes | Brands |
|---|---|---|
| TV | 53 | Andersson, Bauhn, Bush, Croma, Disney, Emerson, FPD, Grundig, Insignia, JVC, Kivi, LG, Magnavox, Montgomery Ward, Noblex, OKI, Philips, Planar, Samsung, Sanyo, Sharp, Sony, Starwind, TCL, Thomson, Toshiba, TurboX, Vizio, Xiaomi |
| Audio | 90 | Bomaker, Cambridge Audio, Clatronic, Denon, Dialog, Edifier, Fosi Audio, Grundig, Harman Kardon, Insignia, JBL, JVC, Kanto, Klipsch, Kmouk, Kogan, LG, Logitech, Marantz, NAD, Onkyo, Panasonic, Persang, Philips, Pioneer, Polk Audio, Proreck, RME, Roberts, Sony, TEAC, Teufel, Ultimea, Yamaha |
| Fan | 35 | Argo, Atomberg, Bush, Consul, DCG, Domo, Dyson, Europace, Honeywell, Hyundai, Klarstein, Levoit, Lucci Air, Mallory, Mitsubishi, Orion, Pacific, Pro Breeze, Rowenta, Seville Classics, Silvercrest, SMC, Sonnenkoenig, Superfan, Vornado, Westinghouse |
| Light | 25 | Closunt, Generic, HLKZine, Iris Ohyama, Matchless, NEC, Osram, Panasonic, Silvercrest, Takizumi, Tween, Westinghouse |
| Projector | 18 | Acer, AuKing, BenQ, Canon, Epson, Gaimoo, NEC, Optoma, Putrims, Sony, Toptro, Wanbo, Yaber |
| Set-top box | 5 | Pace, Silver, Sky, Tesla, ZTE |
| Disc player | 4 | Marantz, Pioneer, Sony |
| Streaming box | 3 | Kaleidescape, MAG, TV89 |

**Missing brands that matter in India:** TVs by Vu, Onida, Videocon, Lloyd, BPL, Micromax, Redmi, OnePlus, Realme, Panasonic,
Hisense and Haier; set-top boxes by Tata Play, Airtel, Dish TV, d2h and Sun Direct. No dataset with a suitable licence
covers them. For these, choose **Android TV or Google TV** if the TV has the Play Store,
**My brand isn't listed** to try the other brands' codes, or import an `.ir` file. Thomson has one code set, from a European
model, which is known not to work on at least one Android model.
