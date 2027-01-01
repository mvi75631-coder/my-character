using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Win32;

[assembly: AssemblyTitle("My Character Installer")]
[assembly: AssemblyProduct("My Character")]
[assembly: AssemblyVersion("1.0.2.0")]

namespace MyCharacterInstaller
{
    static class Program
    {
        private const string AppName = "My Character";
        private const string AppVersion = "1.0.2";
        private const string ResourceName = "MyCharacterApp.zip";
        private const string UninstallRegPath = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\MyCharacter";

        [STAThread]
        static void Main(string[] args)
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);

            bool quiet = args.Any(a => string.Equals(a, "/quiet", StringComparison.OrdinalIgnoreCase)
                                    || string.Equals(a, "/S", StringComparison.OrdinalIgnoreCase));
            bool uninstall = args.Any(a => string.Equals(a, "/uninstall", StringComparison.OrdinalIgnoreCase));

            if (uninstall)
            {
                RunUninstall(quiet);
                return;
            }

            if (quiet)
            {
                InstallCore(null, null, launchAfter: false);
                return;
            }

            Application.Run(new SetupForm());
        }

        internal static string InstallDir
        {
            get
            {
                string localAppData = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
                return Path.Combine(localAppData, "Programs", AppName);
            }
        }

        internal static void InstallCore(Action<int> onProgress, Action<string> onStatus, bool launchAfter)
        {
            if (onStatus != null) onStatus("Closing running instances...");
            foreach (var proc in Process.GetProcessesByName(AppName))
            {
                try
                {
                    proc.CloseMainWindow();
                    if (!proc.WaitForExit(1500)) proc.Kill();
                }
                catch { }
            }

            string targetDir = InstallDir;
            Directory.CreateDirectory(targetDir);
            string oldAppDir = Path.Combine(targetDir, "app");
            if (Directory.Exists(oldAppDir))
            {
                try { Directory.Delete(oldAppDir, true); } catch { }
            }

            if (onStatus != null) onStatus("Extracting My Character application...");
            var asm = Assembly.GetExecutingAssembly();
            using (Stream res = asm.GetManifestResourceStream(ResourceName))
            {
                if (res == null)
                    throw new InvalidOperationException("Embedded application package was not found.");

                using (var archive = new ZipArchive(res, ZipArchiveMode.Read))
                {
                    int total = Math.Max(1, archive.Entries.Count);
                    int done = 0;
                    string fullTargetRoot = Path.GetFullPath(targetDir + Path.DirectorySeparatorChar);

                    foreach (var entry in archive.Entries)
                    {
                        string relPath = entry.FullName.Replace('/', Path.DirectorySeparatorChar);
                        if (string.IsNullOrEmpty(relPath)) continue;
                        string destPath = Path.GetFullPath(Path.Combine(targetDir, relPath));
                        if (!destPath.StartsWith(fullTargetRoot, StringComparison.OrdinalIgnoreCase))
                            continue;

                        if (string.IsNullOrEmpty(entry.Name))
                        {
                            Directory.CreateDirectory(destPath);
                        }
                        else
                        {
                            Directory.CreateDirectory(Path.GetDirectoryName(destPath));
                            entry.ExtractToFile(destPath, true);
                        }
                        done++;
                        if (onProgress != null) onProgress(Math.Min(92, (done * 90) / total));
                    }
                }
            }

            if (onStatus != null) onStatus("Creating Start Menu and Desktop shortcuts...");
            if (onProgress != null) onProgress(95);

            string exePath = Path.Combine(targetDir, AppName + ".exe");
            string uninstallBat = Path.Combine(targetDir, "Uninstall.cmd");
            WriteUninstallerScript(uninstallBat, targetDir);

            string desktopLink = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), AppName + ".lnk");
            string startMenuDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), AppName);
            Directory.CreateDirectory(startMenuDir);
            string startLink = Path.Combine(startMenuDir, AppName + ".lnk");

            CreateShortcut(desktopLink, exePath, targetDir, "My Character - Offline Local AI Chat");
            CreateShortcut(startLink, exePath, targetDir, "My Character - Offline Local AI Chat");

            try
            {
                using (var key = Registry.CurrentUser.CreateSubKey(UninstallRegPath))
                {
                    if (key != null)
                    {
                        key.SetValue("DisplayName", AppName);
                        key.SetValue("DisplayVersion", AppVersion);
                        key.SetValue("Publisher", AppName);
                        key.SetValue("InstallLocation", targetDir);
                        key.SetValue("DisplayIcon", exePath);
                        key.SetValue("UninstallString", "\"" + uninstallBat + "\"");
                        key.SetValue("NoModify", 1, RegistryValueKind.DWord);
                        key.SetValue("NoRepair", 1, RegistryValueKind.DWord);
                    }
                }
            }
            catch { }

            if (onProgress != null) onProgress(100);
            if (onStatus != null) onStatus("Installation complete!");

            if (launchAfter && File.Exists(exePath))
            {
                Process.Start(new ProcessStartInfo
                {
                    FileName = exePath,
                    WorkingDirectory = targetDir,
                    UseShellExecute = true
                });
            }
        }

        private static void WriteUninstallerScript(string batPath, string targetDir)
        {
            string desktopLink = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), AppName + ".lnk");
            string startMenuDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), AppName);
            string script = "@echo off\r\n"
                + "taskkill /F /IM \"" + AppName + ".exe\" >nul 2>&1\r\n"
                + "timeout /t 1 /nobreak >nul\r\n"
                + "del /Q \"" + desktopLink + "\" >nul 2>&1\r\n"
                + "rmdir /S /Q \"" + startMenuDir + "\" >nul 2>&1\r\n"
                + "reg delete \"HKCU\\" + UninstallRegPath + "\" /f >nul 2>&1\r\n"
                + "start \"\" /min cmd /c \"timeout /t 2 /nobreak >nul & rmdir /S /Q \\\"" + targetDir + "\\\"\"\r\n";
            File.WriteAllText(batPath, script);
        }

        private static void RunUninstall(bool quiet)
        {
            string targetDir = InstallDir;
            foreach (var proc in Process.GetProcessesByName(AppName))
            {
                try { proc.Kill(); proc.WaitForExit(1500); } catch { }
            }
            try { File.Delete(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), AppName + ".lnk")); } catch { }
            try { Directory.Delete(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), AppName), true); } catch { }
            try { Registry.CurrentUser.DeleteSubKeyTree(UninstallRegPath, false); } catch { }
            try { if (Directory.Exists(targetDir)) Directory.Delete(targetDir, true); } catch { }

            if (!quiet)
            {
                MessageBox.Show("My Character has been uninstalled cleanly.\nYour saved characters and AI model in AppData\\Local\\MyCharacter were preserved.",
                    AppName, MessageBoxButtons.OK, MessageBoxIcon.Information);
            }
        }

        private static void CreateShortcut(string shortcutPath, string targetPath, string workDir, string description)
        {
            try
            {
                Type shellType = Type.GetTypeFromProgID("WScript.Shell");
                if (shellType == null) return;
                dynamic shell = Activator.CreateInstance(shellType);
                try
                {
                    dynamic sc = shell.CreateShortcut(shortcutPath);
                    sc.TargetPath = targetPath;
                    sc.WorkingDirectory = workDir;
                    sc.IconLocation = targetPath + ",0";
                    sc.Description = description;
                    sc.Save();
                }
                finally
                {
                    Marshal.FinalReleaseComObject(shell);
                }
            }
            catch { }
        }
    }

    sealed class SetupForm : Form
    {
        private readonly Label statusLabel;
        private readonly ProgressBar bar;

        public SetupForm()
        {
            Text = "My Character Setup";
            Width = 440;
            Height = 195;
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            StartPosition = FormStartPosition.CenterScreen;
            BackColor = Color.FromArgb(11, 13, 18);
            ForeColor = Color.FromArgb(243, 245, 250);
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

            var title = new Label
            {
                Text = "Installing My Character (v1.0.2)",
                Font = new Font("Segoe UI", 12f, FontStyle.Bold),
                ForeColor = Color.FromArgb(243, 245, 250),
                Location = new Point(24, 22),
                AutoSize = true
            };

            statusLabel = new Label
            {
                Text = "Preparing files...",
                Font = new Font("Segoe UI", 9.5f),
                ForeColor = Color.FromArgb(154, 164, 184),
                Location = new Point(24, 56),
                Size = new Size(376, 22)
            };

            bar = new ProgressBar
            {
                Location = new Point(24, 88),
                Size = new Size(376, 22),
                Minimum = 0,
                Maximum = 100
            };

            Controls.Add(title);
            Controls.Add(statusLabel);
            Controls.Add(bar);

            Shown += async (s, e) => await StartInstallAsync();
        }

        private async Task StartInstallAsync()
        {
            try
            {
                await Task.Run(() => Program.InstallCore(
                    pct => BeginInvoke((Action)(() => bar.Value = Math.Max(0, Math.Min(100, pct)))),
                    msg => BeginInvoke((Action)(() => statusLabel.Text = msg)),
                    launchAfter: true
                ));
                await Task.Delay(350);
                Close();
            }
            catch (Exception ex)
            {
                MessageBox.Show("Installation failed:\n" + ex.Message, "My Character Setup",
                    MessageBoxButtons.OK, MessageBoxIcon.Error);
                Close();
            }
        }
    }
}
