using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Reflection;

namespace Vidensa.Desktop;

internal sealed class FfmpegRunner
{
    // Pin the bundled upstream build in desktop/THIRD-PARTY-NOTICES.md and the Windows workflow.
    private const string BundleId = "N-130314-g0fdbea2f63";
    private static readonly string ToolDirectory = Path.Combine(Path.GetTempPath(), "Vidensa", "ffmpeg", BundleId);

    public async Task CompressAsync(string input, string output, int maxLongEdge, string preset,
        IProgress<double> progress, CancellationToken token)
    {
        var tools = EnsureTools();
        var info = await ProbeAsync(tools.Probe, input, token);
        var args = new List<string> { "-hide_banner", "-nostdin", "-y", "-i", input, "-map", "0:v:0", "-map", "0:a?",
            "-c:v", "libx264", "-preset", preset, "-crf", "27" };
        if (maxLongEdge > 0 && info.Width > 0 && info.Height > 0)
        {
            var scale = FitWithin(info.Width, info.Height, maxLongEdge);
            args.Add("-vf"); args.Add($"scale={scale.Width}:{scale.Height}");
        }
        args.AddRange(new[] { "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", "-progress", "pipe:1", "-nostats", output });

        var start = NewStartInfo(tools.Encoder, args);
        using var process = new Process { StartInfo = start, EnableRaisingEvents = true };
        if (!process.Start()) throw new InvalidOperationException("FFmpeg did not start.");
        using var cancellation = token.Register(() => TryKill(process));
        var stderrTask = process.StandardError.ReadToEndAsync();
        try
        {
            while (await process.StandardOutput.ReadLineAsync(token) is { } line)
            {
                if (!line.StartsWith("out_time_ms=", StringComparison.Ordinal) || info.DurationSeconds <= 0) continue;
                if (long.TryParse(line.AsSpan("out_time_ms=".Length), NumberStyles.Integer, CultureInfo.InvariantCulture, out var microseconds))
                    progress.Report(Math.Clamp(microseconds / 1_000_000d / info.DurationSeconds * 100d, 0d, 99.5d));
            }
            await process.WaitForExitAsync(token);
        }
        catch
        {
            TryKill(process);
            throw;
        }

        var stderr = await stderrTask;
        if (process.ExitCode != 0)
        {
            try { if (File.Exists(output)) File.Delete(output); } catch { }
            var detail = string.Join(Environment.NewLine, stderr.Split('\n').TakeLast(18)).Trim();
            throw new InvalidOperationException(string.IsNullOrWhiteSpace(detail) ? $"FFmpeg exited with code {process.ExitCode}." : detail);
        }
        if (!File.Exists(output) || new FileInfo(output).Length <= 0)
            throw new InvalidOperationException("FFmpeg completed but no non-empty output file was found.");
        progress.Report(100);
    }

    private static async Task<(int Width, int Height, double DurationSeconds)> ProbeAsync(string ffprobe, string input, CancellationToken token)
    {
        var start = NewStartInfo(ffprobe, new[] { "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height:format=duration", "-of", "default=noprint_wrappers=1", input });
        using var process = new Process { StartInfo = start };
        if (!process.Start()) throw new InvalidOperationException("FFprobe did not start.");
        using var cancellation = token.Register(() => TryKill(process));
        var stdoutTask = process.StandardOutput.ReadToEndAsync(token);
        var stderrTask = process.StandardError.ReadToEndAsync(token);
        await process.WaitForExitAsync(token);
        var stdout = await stdoutTask;
        var stderr = await stderrTask;
        if (process.ExitCode != 0) throw new InvalidOperationException("Could not read video details: " + stderr.Trim());
        var values = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        foreach (var line in stdout.Split(new[] { '\r', '\n' }, StringSplitOptions.RemoveEmptyEntries))
        {
            var split = line.Split('=', 2);
            if (split.Length == 2) values[split[0]] = split[1];
        }
        int.TryParse(values.GetValueOrDefault("width"), NumberStyles.Integer, CultureInfo.InvariantCulture, out var width);
        int.TryParse(values.GetValueOrDefault("height"), NumberStyles.Integer, CultureInfo.InvariantCulture, out var height);
        double.TryParse(values.GetValueOrDefault("duration"), NumberStyles.Float, CultureInfo.InvariantCulture, out var duration);
        return (width, height, duration);
    }

    private static (int Width, int Height) FitWithin(int width, int height, int limit)
    {
        var ratio = Math.Min(1d, (double)limit / Math.Max(width, height));
        static int Even(int value) => Math.Max(2, value / 2 * 2);
        return (Even((int)Math.Round(width * ratio)), Even((int)Math.Round(height * ratio)));
    }

    private static (string Encoder, string Probe) EnsureTools()
    {
        Directory.CreateDirectory(ToolDirectory);
        var encoder = Extract("Vidensa.Desktop.ffmpeg.exe", Path.Combine(ToolDirectory, "ffmpeg.exe"));
        var probe = Extract("Vidensa.Desktop.ffprobe.exe", Path.Combine(ToolDirectory, "ffprobe.exe"));
        return (encoder, probe);
    }

    private static string Extract(string resourceName, string destination)
    {
        if (File.Exists(destination) && new FileInfo(destination).Length > 1024) return destination;
        using var source = Assembly.GetExecutingAssembly().GetManifestResourceStream(resourceName)
            ?? throw new InvalidOperationException("The bundled FFmpeg tools are missing. Use the Windows CI build of Vidensa.");
        var temporary = destination + ".partial";
        using (var output = new FileStream(temporary, FileMode.Create, FileAccess.Write, FileShare.None)) source.CopyTo(output);
        if (File.Exists(destination)) File.Delete(destination);
        File.Move(temporary, destination);
        return destination;
    }

    private static ProcessStartInfo NewStartInfo(string executable, IEnumerable<string> args)
    {
        var info = new ProcessStartInfo(executable) { UseShellExecute = false, CreateNoWindow = true,
            RedirectStandardOutput = true, RedirectStandardError = true, StandardOutputEncoding = System.Text.Encoding.UTF8,
            StandardErrorEncoding = System.Text.Encoding.UTF8 };
        foreach (var arg in args) info.ArgumentList.Add(arg);
        return info;
    }

    private static void TryKill(Process process)
    {
        try { if (!process.HasExited) process.Kill(entireProcessTree: true); } catch { }
    }
}
