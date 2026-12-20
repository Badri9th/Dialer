# SwiftDial GitHub Actions & Release Signing Setup

This repository includes a ready-to-use GitHub Actions release pipeline at `.github/workflows/release.yml` that builds a **signed release APK**, publishes it to **GitHub Releases**, and updates `version.json` automatically for the in-app **Check for Updates** popup.

## 1. Generate Your Release Signing Key (Local Machine)

Run this command once on your computer (keep the `.jks` file safe and **never commit it to Git**):

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

> **Important:** The alias **must** be `upload` because `app/build.gradle.kts` expects `keyAlias = "upload"`.

## 2. Convert the Keystore to Base64

### Linux / macOS
```bash
# Linux
base64 -w 0 my-upload-key.jks > keystore.base64.txt

# macOS
base64 -i my-upload-key.jks | tr -d '\n' > keystore.base64.txt
```

### Windows (PowerShell)
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks")) | Set-Content -NoNewline keystore.base64.txt
```

Copy the entire single-line string from `keystore.base64.txt`, then delete `keystore.base64.txt`.

## 3. Add GitHub Repository Secrets

Go to your GitHub repository: **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret Name | Value |
| --- | --- |
| `KEYSTORE_BASE64` | The single-line Base64 output from step 2 |
| `STORE_PASSWORD` | The keystore password you entered in `keytool` |
| `KEY_PASSWORD` | The key password you entered in `keytool` (same as store password on PKCS12) |

*(Optional: you do not need `KEY_ALIAS` because it is fixed to `upload` in `app/build.gradle.kts`.)*

## 4. Configure the In-App Update URL

Inside SwiftDial on your phone:
1. Open **Settings → App Updates**.
2. Enter your raw GitHub `version.json` URL:
   ```
   https://raw.githubusercontent.com/<YOUR_USERNAME>/<YOUR_REPO>/main/version.json
   ```
   *(Replace `main` with `master` if that is your default branch.)*
3. Tap **Check for Updates**.

## 5. Publish a New Release

1. Increment `versionCode` and `versionName` in `app/build.gradle.kts`:
   ```kotlin
   versionCode = 2
   versionName = "1.1"
   ```
2. Commit and push your change, then push a matching tag:
   ```bash
   git tag v1.1
   git push origin v1.1
   ```
   Or trigger **Actions → Build & Publish Signed APK → Run workflow** manually.

The workflow will:
- Decode `KEYSTORE_BASE64` temporarily on the runner (deleted at the end of the job).
- Build `app-release.apk` signed with your key.
- Generate a `.sha256` checksum.
- Publish the GitHub Release (`SwiftDial vX.Y`).
- Update and commit `version.json` so installed apps immediately detect the update and show the update popup.

## Security & Distribution Note

- **Never** commit `my-upload-key.jks` or keystore passwords into your repo.
- `REQUEST_INSTALL_PACKAGES` is declared so users can install signed updates downloaded directly from GitHub Releases. If you later publish to Google Play, use a separate Play-compliant build without self-updating APK installation.
