using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;

namespace UniversalCopy.Windows;

public sealed class FirebaseRestClient : IDisposable
{
    private readonly HttpClient _http = new();
    private readonly string _apiKey;
    private readonly string _projectId;
    private string? _idToken;

    public FirebaseRestClient(string configPath)
    {
        using var doc = JsonDocument.Parse(File.ReadAllText(configPath));
        _projectId = doc.RootElement.GetProperty("project_info").GetProperty("project_id").GetString()!;
        _apiKey = doc.RootElement.GetProperty("client")[0].GetProperty("api_key")[0].GetProperty("current_key").GetString()!;
    }

    private async Task AuthenticateAsync()
    {
        if (_idToken != null) return;
        using var response = await _http.PostAsync($"https://identitytoolkit.googleapis.com/v1/accounts:signUp?key={_apiKey}", new StringContent("{\"returnSecureToken\":true}", Encoding.UTF8, "application/json"));
        response.EnsureSuccessStatusCode();
        using var json = JsonDocument.Parse(await response.Content.ReadAsStringAsync());
        _idToken = json.RootElement.GetProperty("idToken").GetString();
        _http.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", _idToken);
    }

    private string CollectionUrl(string room) => $"https://firestore.googleapis.com/v1/projects/{_projectId}/databases/(default)/documents/rooms/{Uri.EscapeDataString(room)}/clips";

    public async Task<IReadOnlyList<ClipboardItem>> GetClipsAsync(string room)
    {
        await AuthenticateAsync();
        using var response = await _http.GetAsync(CollectionUrl(room) + "?pageSize=30&orderBy=createdAt%20desc");
        response.EnsureSuccessStatusCode();
        using var json = JsonDocument.Parse(await response.Content.ReadAsStringAsync());
        if (!json.RootElement.TryGetProperty("documents", out var documents)) return [];
        return documents.EnumerateArray().Select(d => {
            var fields = d.GetProperty("fields");
            return new ClipboardItem(d.GetProperty("name").GetString()!.Split('/').Last(), fields.GetProperty("text").GetProperty("stringValue").GetString() ?? "", fields.TryGetProperty("device", out var device) ? device.GetProperty("stringValue").GetString() ?? "Device" : "Device");
        }).ToList();
    }

    public async Task ClearAsync(string room, IEnumerable<string> ids)
    {
        await AuthenticateAsync();
        foreach (var id in ids) {
            using var response = await _http.DeleteAsync(CollectionUrl(room) + "/" + Uri.EscapeDataString(id));
            response.EnsureSuccessStatusCode();
        }
    }

    public void Dispose() => _http.Dispose();
}
