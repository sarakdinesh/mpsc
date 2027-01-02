# Roadmap and known limitations

| Phase | Contents | State |
|---|---|---|
| 1 | App foundation, design, databases, hardware detection | Built |
| 2 | IR engine, brand catalog, TV remote, code testing, Wi-Fi IR bridge | Built; needs testing with real hardware |
| 3 | TVs over Wi-Fi: Android TV and Google TV, Samsung, LG, Roku; discovery on the home network | Android TV and discovery built; the others are next |
| 4 | Air conditioners. Fans, projectors, set-top boxes and audio already work by IR; this phase widens them | Planned |
| 5 | Bluetooth, NFC shortcuts, compatible smart lights | Planned |
| 6 | Matter, MQTT and appliances with a local interface | Planned |
| 7 | Custom remotes, scenes and schedules, backup and restore | Planned |
| 8 | Hardware test programme, performance, Play release | Planned |

## Known limitations

**Physical limits that software can't remove**
- Infrared needs an IR transmitter. A phone without one needs a bridge.
- Infrared is one-way. The app can't know whether a command worked or what state the appliance is in.
- Wi-Fi control can't switch on a TV that turns its network off in standby.
- Fridges and most washers have no local interface, only the maker's cloud, which this app will not use.
- A phone can't send HDMI-CEC itself; only a TV or box connected by HDMI can.

**Limits of this version**
- No real appliance has been confirmed working yet. The Android TV part was tested against two simulated TVs.
- With 0.2.0, one user's Thomson Android TV was never found over Wi-Fi. 0.2.1 didn't find it either, and the TV may not run Android TV at all. 0.2.2 adds a network check to find out.
- One user reported that the only Thomson code doesn't control their Thomson Android TV, although it does obey infrared.
- Several popular Indian TV brands and all Indian DTH boxes have no codes. See [Compatibility](COMPATIBILITY.md).
- Text is English only and written in the code, so translation needs it moved to resources first.
- There is no backup file yet. Remotes move to a new phone only through Android's direct phone-to-phone copy.
- An Android TV must be paired again on a new phone, because its key never leaves the old one.
- Typing text on an Android TV isn't supported.
- A bridge with a web password isn't supported.
- Buttons can't be learned from an original remote, because phones have IR transmitters but no usable IR receivers.
