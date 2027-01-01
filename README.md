# Viora Files

A native Java file manager for Android 10 and newer. Browse files, compare duplicates and work with documents offline.

[Download the 1.4.1 preview APK](https://github.com/orisakume/Viora-Files/releases/download/v1.4.1/Viora-Files-1.4.1.apk) · [Release notes](https://github.com/orisakume/Viora-Files/releases/tag/v1.4.1)

## Screenshots

<p>
  <img src="screenshots/home.png" width="23%" alt="Home">
  <img src="screenshots/quick-access.png" width="23%" alt="Quick access">
  <img src="screenshots/storage.png" width="23%" alt="Storage analyser">
  <img src="screenshots/duplicates.png" width="23%" alt="Duplicate Finder">
</p>

Screenshots from an Android emulator with sample data.

## What's inside

- Browse by album, file type or folder in List, Grid and Waterfall views. Customize the dock and Quick access.
- Compare duplicate files by size, partial reads and SHA-256. Review extra copies before moving them to Recently deleted.
- Preview and extract ZIP archives, batch rename files, convert images and export PDF pages.
- Read PDFs, plain text, Markdown and CSV. Office previews show text. Full layouts use the optional separate Collabora Office app.
- Check file hashes and review suspicious filenames or file types with File Guard.

## Storage measurements

Viora uses decimal units throughout (1 KB = 1,000 bytes, 1 MB = 1,000,000 bytes). The storage meter includes system and private storage. The category breakdown counts indexed files only. Parent folders include their subfolders. Moving files to Recently deleted keeps those files on the device until they are purged.

## Before installing

This preview is signed with an Android debug key. Try it with sample files first. Android may require All files access for browsing shared storage. Restore anything you need from Recently deleted, quarantine or the vault before uninstalling. Uninstalling can remove app-owned files.

File Guard works locally. Optional updates download a public [ThreatCluster hash list](https://github.com/Jam0k/Public-Feeds-IOCs) from GitHub. Scans do not upload filenames or hashes. A match needs review, and a clean result cannot guarantee safety.

## Build on Windows

Install Python 3, Android Studio with its bundled JDK, SDK Platform 35 and Build Tools 36.0.0. The script uses ANDROID_HOME and JAVA_HOME when set. It expects your Android debug keystore in the standard .android directory.

    python build-motion.py

The script compiles the app, aligns the APK and verifies its signature. Your own signing key will produce a different signature. The app ID is com.viora.files.

## Tests and dependencies

Run ./run-tests.sh on a Unix-like system with a JDK, Android SDK and ANDROID_HOME configured. The tests cover file operations, ZIP round trips, trash and duplicate detection.

PDFBox Android and its third-party notices are included in [libs](libs/).
