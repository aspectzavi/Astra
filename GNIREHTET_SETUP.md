# Gnirehtet Windows setup

This guide uses the extracted Rust package:

```text
C:\Users\Windows\Desktop\gnirehtet-rust-win64-v2.5.1\gnirehtet-rust-win64
```

The folder should contain:

- `gnirehtet.exe`
- `gnirehtet.apk`
- `gnirehtet-run.cmd`
- `adb.exe`
- `AdbWinApi.dll`
- `AdbWinUsbApi.dll`

Gnirehtet provides reverse tethering: the Android phone uses the Windows computer's internet connection through ADB. It does not require root.

## Method 1: USB debugging

### Phone setup

1. Open Settings → About phone.
2. Tap Build number seven times to enable Developer options.
3. Open Developer options.
4. Enable USB debugging.
5. Connect the phone to the computer with USB.
6. Accept the RSA authorization prompt on the phone.

### Check the connection

Open PowerShell:

```powershell
cd "C:\Users\Windows\Desktop\gnirehtet-rust-win64-v2.5.1\gnirehtet-rust-win64"
.\adb.exe devices
```

Expected result:

```text
List of devices attached
YOUR_SERIAL_NUMBER    device
```

If it says `unauthorized`, unlock the phone and accept the prompt. If no device appears, try another cable/USB port and make sure the phone is not set to charge-only with debugging disabled.

### Start reverse tethering

For one connected phone:

```powershell
.\gnirehtet.exe run
```

If more than one device is connected:

```powershell
.\gnirehtet.exe run YOUR_SERIAL_NUMBER
```

The command installs the Gnirehtet client if needed, starts the Android VPN, and starts the relay. Keep this PowerShell window open.

Stop it with:

```text
Ctrl+C
```

You can also double-click `gnirehtet-run.cmd` for a one-device USB session.

## Method 2: Wireless Debugging

Wireless Debugging normally requires Android 11 or newer. The phone and computer must be on the same Wi-Fi network.

### Pair the phone

1. On the phone, open Developer options → Wireless debugging.
2. Enable Wireless debugging.
3. Tap Pair device with pairing code.
4. Note the pairing IP, pairing port, and six-digit pairing code.

Run:

```powershell
cd "C:\Users\Windows\Desktop\gnirehtet-rust-win64-v2.5.1\gnirehtet-rust-win64"
.\adb.exe pair PHONE_IP:PAIRING_PORT
```

Enter the six-digit code when prompted.

### Connect the phone

Return to the main Wireless debugging screen and note the IP address and ADB port. Then run:

```powershell
.\adb.exe connect PHONE_IP:ADB_PORT
.\adb.exe devices
```

Expected result:

```text
PHONE_IP:ADB_PORT    device
```

Start Gnirehtet using the wireless serial:

```powershell
.\gnirehtet.exe run PHONE_IP:ADB_PORT
```

Keep the phone and computer on the same Wi-Fi network and keep Wireless debugging enabled.

## How to confirm it works

- `adb devices` reports the phone as `device`.
- Gnirehtet starts without an error.
- Android shows a VPN/key icon or a Gnirehtet VPN notification.
- Disable mobile data on the phone while keeping the tunnel running.
- Open a website or Astra. If internet still works, reverse tethering is active.

## Reconnect after a Wi-Fi or port change

Wireless Debugging ports can change. Run:

```powershell
.\adb.exe disconnect
.\adb.exe connect PHONE_IP:NEW_ADB_PORT
.\adb.exe devices
.\gnirehtet.exe run PHONE_IP:NEW_ADB_PORT
```

If Gnirehtet says the client is already running, stop it first:

```powershell
.\gnirehtet.exe stop PHONE_IP:ADB_PORT
.\gnirehtet.exe run PHONE_IP:ADB_PORT
```

## Useful commands

```powershell
.\adb.exe devices
.\adb.exe disconnect
.\gnirehtet.exe install
.\gnirehtet.exe start
.\gnirehtet.exe stop
.\gnirehtet.exe tunnel
.\gnirehtet.exe run
```

## Troubleshooting

| Problem | Fix |
|---|---|
| No device listed | Enable USB/Wireless debugging, reconnect, and accept authorization |
| `unauthorized` | Unlock the phone and accept the RSA prompt |
| Wireless pairing fails | Confirm both devices use the same Wi-Fi and use the pairing port, not the ADB port |
| Wireless connect fails | Use the current ADB port shown on the main Wireless debugging screen |
| Internet does not work | Keep Gnirehtet running and confirm the VPN permission was accepted |
| Tunnel stops after disconnect | Reconnect ADB and run `gnirehtet tunnel` or restart `gnirehtet run` |
| Multiple phones connected | Always provide the device serial to `run`, `start`, or `stop` |

USB is usually more stable. Wireless Debugging is convenient but may disconnect when the phone changes networks, sleeps aggressively, or Wireless Debugging assigns a new port.

