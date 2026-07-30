using System.Reflection;
using System.Text.Json;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Threading;

namespace UniversalCopy.Windows;

public partial class MainWindow : Window
{
    private const int HotkeyId = 0x5543;
    private readonly FirebaseRestClient _firebase;
    private readonly DispatcherTimer _timer = new() { Interval = TimeSpan.FromSeconds(3) };
    private readonly string _settingsPath = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "UniversalCopy", "settings.json");
    private List<ClipboardItem> _items = [];
    private IntPtr _previousWindow;
    private IntPtr _windowHandle;

    public MainWindow()
    {
        InitializeComponent();
        _firebase = new FirebaseRestClient(Path.Combine(AppContext.BaseDirectory, "google-services.json"));
        var settings = LoadSettings();
        RoomBox.Text = settings.RoomCode;
        AutoStartBox.IsChecked = IsAutoStartEnabled();
        _timer.Tick += async (_, _) => await RefreshAsync();
        Loaded += async (_, _) => { if (!string.IsNullOrWhiteSpace(RoomBox.Text)) await ConnectAsync(); };
    }

    protected override void OnSourceInitialized(EventArgs e)
    {
        base.OnSourceInitialized(e);
        _windowHandle = new WindowInteropHelper(this).Handle;
        HwndSource.FromHwnd(_windowHandle).AddHook(WindowProc);
        NativeMethods.RegisterHotKey(_windowHandle, HotkeyId, NativeMethods.MOD_WIN | NativeMethods.MOD_SHIFT, NativeMethods.VK_U);
    }

    private IntPtr WindowProc(IntPtr hwnd, int message, IntPtr wParam, IntPtr lParam, ref bool handled)
    {
        if (message == NativeMethods.WM_HOTKEY && wParam.ToInt32() == HotkeyId) {
            _previousWindow = NativeMethods.GetForegroundWindow();
            if (IsVisible) Hide(); else { Show(); Activate(); Topmost = true; Topmost = false; }
            handled = true;
        }
        return IntPtr.Zero;
    }

    private async void Connect_Click(object sender, RoutedEventArgs e) => await ConnectAsync();
    private async Task ConnectAsync()
    {
        RoomBox.Text = new string(RoomBox.Text.ToUpperInvariant().Where(char.IsLetterOrDigit).Take(12).ToArray());
        if (RoomBox.Text.Length < 4) { StatusText.Text = "Enter at least 4 letters or numbers"; return; }
        SaveSettings(new AppSettings { RoomCode = RoomBox.Text });
        StatusText.Text = "Connecting…";
        await RefreshAsync();
        _timer.Start();
    }

    private async Task RefreshAsync()
    {
        if (string.IsNullOrWhiteSpace(RoomBox.Text)) return;
        try {
            _items = (await _firebase.GetClipsAsync(RoomBox.Text)).ToList();
            ClipsList.ItemsSource = _items;
            StatusText.Text = $"{RoomBox.Text} · {_items.Count} items";
        } catch (Exception ex) { StatusText.Text = ex.Message; }
    }

    private async void Clear_Click(object sender, RoutedEventArgs e)
    {
        if (_items.Count == 0) return;
        await _firebase.ClearAsync(RoomBox.Text, _items.Select(x => x.Id));
        await RefreshAsync();
    }

    private async void Clip_Click(object sender, RoutedEventArgs e)
    {
        if (sender is not Button { Tag: string text }) return;
        Clipboard.SetText(text);
        Hide();
        if (_previousWindow == IntPtr.Zero || _previousWindow == _windowHandle) return;
        NativeMethods.SetForegroundWindow(_previousWindow);
        await Task.Delay(120);
        NativeMethods.keybd_event(NativeMethods.VK_CONTROL, 0, 0, UIntPtr.Zero);
        NativeMethods.keybd_event(NativeMethods.VK_V, 0, 0, UIntPtr.Zero);
        NativeMethods.keybd_event(NativeMethods.VK_V, 0, NativeMethods.KEYEVENTF_KEYUP, UIntPtr.Zero);
        NativeMethods.keybd_event(NativeMethods.VK_CONTROL, 0, NativeMethods.KEYEVENTF_KEYUP, UIntPtr.Zero);
    }

    private void AutoStart_Changed(object sender, RoutedEventArgs e) { if (IsLoaded) SetAutoStart(AutoStartBox.IsChecked == true); }
    private void SetAutoStart(bool enabled)
    {
        var shortcut = StartupShortcutPath();
        if (!enabled) { if (File.Exists(shortcut)) File.Delete(shortcut); return; }
        var shellType = Type.GetTypeFromProgID("WScript.Shell")!;
        var shell = Activator.CreateInstance(shellType)!;
        var link = shellType.InvokeMember("CreateShortcut", BindingFlags.InvokeMethod, null, shell, [shortcut])!;
        link.GetType().InvokeMember("TargetPath", BindingFlags.SetProperty, null, link, [Environment.ProcessPath!]);
        link.GetType().InvokeMember("WorkingDirectory", BindingFlags.SetProperty, null, link, [AppContext.BaseDirectory]);
        link.GetType().InvokeMember("Save", BindingFlags.InvokeMethod, null, link, null);
    }

    private static string StartupShortcutPath() => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Startup), "Universal Copy.lnk");
    private static bool IsAutoStartEnabled() => File.Exists(StartupShortcutPath());
    private AppSettings LoadSettings() { try { return JsonSerializer.Deserialize<AppSettings>(File.ReadAllText(_settingsPath)) ?? new(); } catch { return new(); } }
    private void SaveSettings(AppSettings settings) { Directory.CreateDirectory(Path.GetDirectoryName(_settingsPath)!); File.WriteAllText(_settingsPath, JsonSerializer.Serialize(settings)); }
    private void Header_Drag(object sender, MouseButtonEventArgs e) { if (e.LeftButton == MouseButtonState.Pressed) DragMove(); }
    private void Close_Click(object sender, RoutedEventArgs e) => Hide();
    protected override void OnClosed(EventArgs e) { NativeMethods.UnregisterHotKey(_windowHandle, HotkeyId); _firebase.Dispose(); base.OnClosed(e); }
}
