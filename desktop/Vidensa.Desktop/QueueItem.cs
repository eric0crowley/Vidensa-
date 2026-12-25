using System.ComponentModel;
using System.IO;
using System.Runtime.CompilerServices;

namespace Vidensa.Desktop;

public sealed class QueueItem : INotifyPropertyChanged
{
    private string _stateKey;
    private string _stateText;
    private bool _isPersian;
    private string _progressText = "—";
    private string _outputName = "—";
    public string SourcePath { get; }
    public string FileName => Path.GetFileName(SourcePath);
    public string StateText { get => _stateText; private set { _stateText = value; OnPropertyChanged(); } }
    public string ProgressText { get => _progressText; set { _progressText = value; OnPropertyChanged(); } }
    public string OutputName { get => _outputName; set { _outputName = value; OnPropertyChanged(); } }

    public QueueItem(string path, string readyText, bool isPersian) { SourcePath = path; _stateKey = "ready"; _isPersian = isPersian; _stateText = readyText; }
    public void SetState(string state) { _stateKey = state; StateText = Localize(state, _isPersian); }
    public void UseLanguage(bool persian) { _isPersian = persian; StateText = Localize(_stateKey, persian); }
    public event PropertyChangedEventHandler? PropertyChanged;
    private static string Localize(string state, bool fa) => (state, fa) switch
    {
        ("ready", true) => "آماده", ("ready", false) => "Ready",
        ("working", true) => "در حال فشرده‌سازی", ("working", false) => "Compressing",
        ("missing", true) => "فایل پیدا نشد", ("missing", false) => "Source missing",
        ("done", true) => "تمام شد", ("done", false) => "Done",
        ("cancelled", true) => "لغو شد", ("cancelled", false) => "Cancelled",
        ("failed", true) => "ناموفق", ("failed", false) => "Failed",
        _ => state
    };
    private void OnPropertyChanged([CallerMemberName] string? name = null) => PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(name));
}
