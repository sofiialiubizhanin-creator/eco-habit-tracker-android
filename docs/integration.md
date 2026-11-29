# Full Integration: Phone ↔ Backend ↔ Gemini

How to run the complete scenario on a **physical Android phone** with the backend on a **Windows PC**
in the same Wi-Fi network.

## 1. Setup used in this project

| Item | Value |
|---|---|
| PC | Windows, backend started with `python -m app` (Uvicorn, FastAPI) |
| Backend listens on | `0.0.0.0:8000` (all network interfaces of the PC) |
| PC address in the Wi-Fi network | `http://192.168.1.105:8000` |
| Phone | Physical Android device, same Wi-Fi as the PC, app installed from Android Studio (debug build) |
| Backend address in the app | `backend.url` in `android/local.properties` → `BuildConfig.BACKEND_URL` |
| AI | Google Gemini API, model `gemini-3.5-flash-lite`, key in `backend/.env` |

```
Phone (EcoHabit app) --HTTP, Wi-Fi--> PC :8000 (FastAPI) --HTTPS, internet--> Gemini API
```

Why not `localhost`: on the phone, `localhost` means the phone itself. The phone must use the
PC's address in the local network. (`10.0.2.2` works only in the Android emulator.)

## 2. Find the PC's address

In `cmd` on the PC:

```bat
ipconfig
```

Under **Wireless LAN adapter Wi-Fi**, take **IPv4 Address**, e.g. `192.168.0.105`.
Ignore adapters such as *vEthernet*, *VirtualBox* or *VPN*.

The address can change after a router restart. If the app suddenly can't connect, check it again.

## 3. Allow the connection in Windows

The phone connects *to* the PC, and Windows blocks incoming connections by default.

**3.1. Wi-Fi network must be "Private".**
Settings → Network & internet → Wi-Fi → *(your network)* → **Network profile type: Private**.

**3.2. Allow port 8000 in Windows Firewall.** Open **PowerShell as Administrator**
(Start → type *PowerShell* → right-click → *Run as administrator*) and run:

```powershell
New-NetFirewallRule -DisplayName "EcoHabit backend (port 8000)" -Direction Inbound -Protocol TCP -LocalPort 8000 -Action Allow -Profile Private
```

This opens only port 8000 and only on private networks (home Wi-Fi), not in public Wi-Fi.
To remove the rule later:

```powershell
Remove-NetFirewallRule -DisplayName "EcoHabit backend (port 8000)"
```

## 4. Start both components

**Backend (PC).** In `cmd`, from the backend folder:

```bat
cd %USERPROFILE%\Documents\GitHub\eco-habit-tracker-android\backend
.venv\Scripts\activate
python -m app
```

Expected: `Uvicorn running on http://0.0.0.0:8000`. Keep this window open.

**Check from the phone's browser first** (without the app): open `http://<PC_IP>:8000/health`.
Expected: `{"status":"ok","version":"0.1.0","ai_configured":true}`.
If this does not open, the app won't work either; see section 7.

**Mobile app (Android Studio).**
1. `android/local.properties` contains `backend.url=http://<PC_IP>:8000/`.
2. Phone connected by USB (USB debugging on), selected in the device list.
3. **Run ▶**. After changing `local.properties`, run again so the new address is built into the app.

## 5. Run the scenario

1. Type e.g. *"Cycled 5 km to university instead of taking the bus"* and tap **Analyze**.
2. The app shows **Analyzing…**, then a result card with the category, CO₂ saved and a tip.
3. In the backend window you see a log line from the phone's IP:
   `INFO: 192.168.0.42:xxxxx - "POST /api/v1/analyze HTTP/1.1" 200 OK`

## 6. Result of the integration test

| Item | Value |
|---|---|
| Date | 2026-11-29 |
| PC IP / URL used by the app | `http://192.168.1.105:8000/` (`backend.url` in `android/local.properties`) |
| `/health` from the phone's browser | OK: `{"status":"ok","version":"0.1.0","ai_configured":true}` |
| Analyze from the app | OK: result card with category, CO₂ and tip from Gemini (`gemini-3.5-flash-lite`) |

## 7. Troubleshooting

| Symptom in the app | Likely cause | Fix |
|---|---|---|
| "Can't reach the server…" | Backend not running | Start `python -m app`. |
| "Can't reach the server…" | Firewall blocks port 8000 / network is *Public* | Section 3. |
| "Can't reach the server…" | Phone on a different network (mobile data, guest Wi-Fi) | Connect the phone to the same Wi-Fi as the PC. |
| "Can't reach the server…" | Wrong or old IP in `local.properties` | Check `ipconfig`, update `backend.url`, Run ▶ again. |
| "Can't reach the server…" while `/health` works in the phone's browser | App built with an old address | Run ▶ again after editing `local.properties`. |
| Red card with a server message (e.g. "AI service is busy…") | Backend reached; Gemini problem | See the backend log and `backend/README.md`. |
| Works at home, not at university | Many public/university Wi-Fi networks block device-to-device traffic | Use a home network or a phone hotspot (PC connected to the phone's hotspot; then use the PC's IP in that hotspot network). |
