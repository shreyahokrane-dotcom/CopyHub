# Universal Copy for Windows

The Windows companion is a compact .NET 8 WPF popup that reads the same Firestore
room as the Android app.

## Build

Install the .NET 8 SDK, then run:

```powershell
dotnet publish .\UniversalCopy.Windows\UniversalCopy.Windows.csproj -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true
```

Run `UniversalCopy.exe`, enter the same room code used on Android, and select
**Connect**. Press **Win + Shift + U** from any Windows application to open the
popup. Clicking an item copies it and pastes it into the application that was
focused before the popup appeared.

Enable **Start with Windows** to create a shortcut in the current user's Startup
folder. The app reads Firebase configuration from `google-services.json`, which is
copied from the Android module when the project is built.
