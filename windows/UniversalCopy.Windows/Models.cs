namespace UniversalCopy.Windows;

public sealed record ClipboardItem(string Id, string Text, string Device);

public sealed class AppSettings
{
    public string RoomCode { get; set; } = "";
}
