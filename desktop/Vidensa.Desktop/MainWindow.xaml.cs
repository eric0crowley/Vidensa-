using System.Collections.ObjectModel;
using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Threading;
using Forms = System.Windows.Forms;
using OpenFileDialog = Microsoft.Win32.OpenFileDialog;
using WpfMessageBox = System.Windows.MessageBox;

namespace Vidensa.Desktop;

public partial class MainWindow : Window
{
    private static readonly HashSet<string> VideoExtensions = new(StringComparer.OrdinalIgnoreCase)
        { ".mp4", ".mov", ".mkv", ".webm", ".avi", ".3gp", ".m4v", ".ts", ".mpeg", ".mpg", ".wmv" };
    private readonly ObservableCollection<QueueItem> _queue = new();
    private readonly FfmpegRunner _runner = new();
    private CancellationTokenSource? _jobToken;
    private bool _isPersian;
    private bool _isRunning;

    public MainWindow()
    {
        InitializeComponent();
        QueueGrid.ItemsSource = _queue;
        OutputFolderBox.Text = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyVideos), "Vidensa");
        ApplyLanguage();
    }

    private void LanguageButton_Click(object sender, RoutedEventArgs e)
    {
        _isPersian = !_isPersian;
        ApplyLanguage();
    }

    private void LicenseButton_Click(object sender, RoutedEventArgs e)
    {
        using var stream = typeof(MainWindow).Assembly.GetManifestResourceStream("Vidensa.Desktop.third-party-notices.md");
        using var reader = stream is null ? null : new StreamReader(stream);
        var notices = reader?.ReadToEnd() ?? (_isPersian ? "فایل اطلاعیهٔ مجوزها در این ساخت موجود نیست." : "Third-party license notices are unavailable in this build.");
        WpfMessageBox.Show(this, notices, _isPersian ? "مجوزها و اطلاعیه‌ها" : "Licenses and notices", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private void ApplyLanguage()
    {
        FlowDirection = _isPersian ? System.Windows.FlowDirection.RightToLeft : System.Windows.FlowDirection.LeftToRight;
        Title = _isPersian ? "ویدنسا — فشرده‌ساز ویدیو" : "Vidensa — Video Compressor";
        TitleText.Text = _isPersian ? "ویدنسا" : "VIDENSA";
        SubtitleText.Text = _isPersian ? "فشرده‌سازی ویدیو، ساده و روی همین رایانه" : "Video compression, made simple";
        LanguageButton.Content = _isPersian ? "English" : "فارسی";
        LicenseButton.Content = _isPersian ? "مجوزها" : "Licenses";
        QueueTitle.Text = _isPersian ? "صف پردازش" : "Queue";
        AddFilesButton.Content = _isPersian ? "افزودن ویدیو" : "Add videos";
        AddFolderButton.Content = _isPersian ? "افزودن پوشه" : "Add folder";
        ClearButton.Content = _isPersian ? "پاک‌کردن صف" : "Clear";
        FileColumn.Header = _isPersian ? "ویدیو" : "Video";
        StateColumn.Header = _isPersian ? "وضعیت" : "Status";
        ProgressColumn.Header = _isPersian ? "پیشرفت" : "Progress";
        OutputColumn.Header = _isPersian ? "خروجی" : "Output";
        QualityLabel.Text = _isPersian ? "وضوح" : "Resolution";
        SpeedLabel.Text = _isPersian ? "سرعت انکود" : "Encoding speed";
        DestinationLabel.Text = _isPersian ? "ذخیره در" : "Save to";
        BrowseButton.Content = _isPersian ? "انتخاب…" : "Browse…";
        FooterText.Text = _isPersian ? "فایل‌ها روی همین رایانه می‌مانند؛ پردازش با FFmpeg انجام می‌شود." : "Files stay on this PC. Processing uses FFmpeg.";
        StartButton.Content = _isRunning ? (_isPersian ? "در حال فشرده‌سازی…" : "Compressing…") : (_isPersian ? "شروع فشرده‌سازی" : "Start compression");
        if (StatusText.Text is "Ready" or "آماده") StatusText.Text = _isPersian ? "آماده" : "Ready";
        CancelButton.Content = _isPersian ? "لغو" : "Cancel";
        SetComboLabels();
        foreach (var item in _queue) item.UseLanguage(_isPersian);
    }

    private void SetComboLabels()
    {
        var qualityNames = _isPersian
            ? new[] { "وضوح اصلی", "پیشنهادی · 720p", "متوسط · 480p", "کم · 360p", "240p" }
            : new[] { "Original", "Recommended · 720p", "Medium · 480p", "Small · 360p", "240p" };
        for (var i = 0; i < QualityCombo.Items.Count; i++) ((ComboBoxItem)QualityCombo.Items[i]).Content = qualityNames[i];
        var speedNames = _isPersian
            ? new[] { "بیشترین سرعت · خروجی بزرگ‌تر", "متعادل", "حجم کمتر · کندتر" }
            : new[] { "Fastest · larger output", "Balanced", "Smaller · slower" };
        for (var i = 0; i < SpeedCombo.Items.Count; i++) ((ComboBoxItem)SpeedCombo.Items[i]).Content = speedNames[i];
    }

    private void AddFilesButton_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog { Multiselect = true, CheckFileExists = true,
            Filter = _isPersian ? "ویدیوها|*.mp4;*.mov;*.mkv;*.webm;*.avi;*.3gp;*.m4v;*.ts;*.mpeg;*.mpg;*.wmv|همهٔ فایل‌ها|*.*" : "Video files|*.mp4;*.mov;*.mkv;*.webm;*.avi;*.3gp;*.m4v;*.ts;*.mpeg;*.mpg;*.wmv|All files|*.*" };
        if (dialog.ShowDialog(this) == true) AddPaths(dialog.FileNames);
    }

    private void AddFolderButton_Click(object sender, RoutedEventArgs e)
    {
        using var dialog = new Forms.FolderBrowserDialog { Description = _isPersian ? "پوشهٔ ویدیوها را انتخاب کن" : "Choose a folder containing videos", UseDescriptionForTitle = true };
        if (dialog.ShowDialog() != Forms.DialogResult.OK || string.IsNullOrWhiteSpace(dialog.SelectedPath)) return;
        var found = new List<string>();
        string? outputRoot = null;
        try
        {
            if (!string.IsNullOrWhiteSpace(OutputFolderBox.Text))
                outputRoot = Path.GetFullPath(OutputFolderBox.Text).TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar) + Path.DirectorySeparatorChar;
        }
        catch (Exception) { }
        var pending = new Stack<string>(); pending.Push(dialog.SelectedPath);
        while (pending.Count > 0)
        {
            var directory = pending.Pop();
            if (outputRoot is not null && (Path.GetFullPath(directory).TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar) + Path.DirectorySeparatorChar).StartsWith(outputRoot, StringComparison.OrdinalIgnoreCase)) continue;
            try { foreach (var file in Directory.EnumerateFiles(directory)) if (VideoExtensions.Contains(Path.GetExtension(file))) found.Add(file); }
            catch (UnauthorizedAccessException) { }
            catch (IOException) { }
            try
            {
                foreach (var child in Directory.EnumerateDirectories(directory))
                {
                    var full = Path.GetFullPath(child).TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar) + Path.DirectorySeparatorChar;
                    if (outputRoot is not null && full.StartsWith(outputRoot, StringComparison.OrdinalIgnoreCase)) continue;
                    if ((File.GetAttributes(child) & FileAttributes.ReparsePoint) == 0) pending.Push(child);
                }
            }
            catch (UnauthorizedAccessException) { }
            catch (IOException) { }
        }
        AddPaths(found);
        StatusText.Text = _isPersian ? $"{found.Count} ویدیو به صف افزوده شد" : $"Added {found.Count} video(s) to the queue";
    }

    private void AddPaths(IEnumerable<string> paths)
    {
        var existing = new HashSet<string>(_queue.Select(q => q.SourcePath), StringComparer.OrdinalIgnoreCase);
        foreach (var path in paths.Where(File.Exists).Where(p => VideoExtensions.Contains(Path.GetExtension(p))))
            if (existing.Add(path)) _queue.Add(new QueueItem(path, _isPersian ? "آماده" : "Ready", _isPersian));
        if (_queue.Count > 0) OverallProgress.Value = 0;
    }

    private void ClearButton_Click(object sender, RoutedEventArgs e)
    {
        if (_isRunning) return;
        _queue.Clear(); OverallProgress.Value = 0; StatusText.Text = _isPersian ? "صف پاک شد" : "Queue cleared";
    }

    private void BrowseButton_Click(object sender, RoutedEventArgs e)
    {
        using var dialog = new Forms.FolderBrowserDialog { Description = _isPersian ? "پوشهٔ خروجی را انتخاب کن" : "Choose an output folder", UseDescriptionForTitle = true };
        if (dialog.ShowDialog() == Forms.DialogResult.OK) OutputFolderBox.Text = dialog.SelectedPath;
    }

    private async void StartButton_Click(object sender, RoutedEventArgs e)
    {
        if (_isRunning) return;
        if (_queue.Count == 0) { StatusText.Text = _isPersian ? "اول ویدیو یا پوشه اضافه کن" : "Add videos or a folder first"; return; }
        if (string.IsNullOrWhiteSpace(OutputFolderBox.Text)) { StatusText.Text = _isPersian ? "پوشهٔ خروجی را انتخاب کن" : "Choose an output folder"; return; }
        try { Directory.CreateDirectory(OutputFolderBox.Text); }
        catch (Exception ex) { ShowError(_isPersian ? "ساخت پوشهٔ خروجی ناموفق بود" : "Could not create output folder", ex.Message); return; }

        _isRunning = true; _jobToken = new CancellationTokenSource();
        StartButton.IsEnabled = false; CancelButton.IsEnabled = true; AddFilesButton.IsEnabled = false; AddFolderButton.IsEnabled = false; ClearButton.IsEnabled = false;
        ApplyLanguage();
        var failures = new List<string>();
        var maxLongEdge = int.Parse(((ComboBoxItem)QualityCombo.SelectedItem).Tag.ToString()!);
        var preset = ((ComboBoxItem)SpeedCombo.SelectedItem).Tag.ToString()!;
        var total = _queue.Count;
        var completed = 0;
        try
        {
            for (var i = 0; i < total; i++)
            {
                var item = _queue[i];
                _jobToken.Token.ThrowIfCancellationRequested();
                if (!File.Exists(item.SourcePath)) { item.SetState("missing"); completed++; OverallProgress.Value = completed * 100d / total; continue; }
                string destination;
                try { destination = UniqueOutputPath(OutputFolderBox.Text, Path.GetFileNameWithoutExtension(item.SourcePath)); }
                catch (IOException ex) { item.SetState("failed"); failures.Add($"{item.FileName}: {ex.Message}"); completed++; OverallProgress.Value = completed * 100d / total; continue; }
                item.OutputName = Path.GetFileName(destination);
                item.SetState("working");
                StatusText.Text = _isPersian ? $"فشرده‌سازی {i + 1} از {total}" : $"Compressing {i + 1} of {total}";
                var progress = new Progress<double>(value =>
                {
                    item.ProgressText = $"{value:0}%";
                    OverallProgress.Value = ((i + value / 100d) / total) * 100d;
                });
                try
                {
                    await _runner.CompressAsync(item.SourcePath, destination, maxLongEdge, preset, progress, _jobToken.Token);
                    item.SetState("done"); completed++;
                }
                catch (OperationCanceledException) { item.SetState("cancelled"); throw; }
                catch (Exception ex)
                {
                    item.SetState("failed"); failures.Add($"{item.FileName}: {ex.Message}"); completed++;
                }
                OverallProgress.Value = completed * 100d / total;
            }
            var succeeded = _queue.Count(q => q.ProgressText == "100%");
            StatusText.Text = _isPersian ? $"تمام شد · {succeeded} موفق · {failures.Count} ناموفق" : $"Finished · {succeeded} succeeded · {failures.Count} failed";
        }
        catch (OperationCanceledException)
        {
            StatusText.Text = _isPersian ? "پردازش لغو شد؛ فایل‌های انجام‌شده حفظ شدند" : "Cancelled; completed outputs were kept";
        }
        finally
        {
            _jobToken.Dispose(); _jobToken = null; _isRunning = false;
            StartButton.IsEnabled = true; CancelButton.IsEnabled = false; AddFilesButton.IsEnabled = true; AddFolderButton.IsEnabled = true; ClearButton.IsEnabled = true;
            ApplyLanguage();
            if (failures.Count > 0) ShowError(_isPersian ? "بعضی ویدیوها فشرده نشدند" : "Some videos could not be compressed", string.Join(Environment.NewLine + Environment.NewLine, failures.Take(8)));
        }
    }

    private void CancelButton_Click(object sender, RoutedEventArgs e) => _jobToken?.Cancel();

    private static string UniqueOutputPath(string folder, string stem)
    {
        var candidate = Path.Combine(folder, stem + " (Vidensa).mp4");
        for (var suffix = 2; File.Exists(candidate); suffix++) candidate = Path.Combine(folder, $"{stem} (Vidensa {suffix}).mp4");
        return candidate;
    }

    private void ShowError(string title, string body) => WpfMessageBox.Show(this, body, title, MessageBoxButton.OK, MessageBoxImage.Warning);
}
