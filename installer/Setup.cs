using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Reflection;
using System.Threading.Tasks;
using System.Windows.Forms;

class SetupForm : Form
{
    private readonly CheckBox desktopCheck;
    private readonly CheckBox launchCheck;
    private readonly Button installBtn;
    private readonly Button cancelBtn;
    private readonly Label statusLabel;
    private readonly ProgressBar progressBar;

    public SetupForm()
    {
        Text = "Cài đặt ROMS Print Agent";
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(440, 235);
        Font = new Font("Segoe UI", 9.5f);

        Label title = new Label
        {
            Text = "ROMS Print Agent (v1.0.0)",
            Font = new Font("Segoe UI", 12f, FontStyle.Bold),
            Location = new Point(20, 16),
            AutoSize = true
        };
        Controls.Add(title);

        string installDir = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "ROMS Print Agent"
        );
        Label desc = new Label
        {
            Text = "Ứng dụng sẽ được cài đặt vào:\n" + installDir,
            Location = new Point(20, 48),
            Size = new Size(400, 40)
        };
        Controls.Add(desc);

        desktopCheck = new CheckBox
        {
            Text = "Tạo biểu tượng ngoài Desktop",
            Checked = true,
            Location = new Point(22, 96),
            AutoSize = true
        };
        Controls.Add(desktopCheck);

        launchCheck = new CheckBox
        {
            Text = "Mở ROMS Print Agent ngay sau khi cài đặt",
            Checked = true,
            Location = new Point(22, 122),
            AutoSize = true
        };
        Controls.Add(launchCheck);

        statusLabel = new Label
        {
            Text = "Sẵn sàng cài đặt.",
            Location = new Point(20, 154),
            Size = new Size(400, 20)
        };
        Controls.Add(statusLabel);

        progressBar = new ProgressBar
        {
            Location = new Point(20, 176),
            Size = new Size(400, 10),
            Style = ProgressBarStyle.Marquee,
            Visible = false
        };
        Controls.Add(progressBar);

        installBtn = new Button
        {
            Text = "Cài đặt",
            Location = new Point(244, 196),
            Size = new Size(86, 28)
        };
        installBtn.Click += async (s, e) => await RunInstallAsync(installDir);
        Controls.Add(installBtn);

        cancelBtn = new Button
        {
            Text = "Hủy",
            Location = new Point(336, 196),
            Size = new Size(84, 28)
        };
        cancelBtn.Click += (s, e) => Close();
        Controls.Add(cancelBtn);

        AcceptButton = installBtn;
        CancelButton = cancelBtn;
    }

    private async Task RunInstallAsync(string installDir)
    {
        installBtn.Enabled = false;
        cancelBtn.Enabled = false;
        desktopCheck.Enabled = false;
        launchCheck.Enabled = false;
        progressBar.Visible = true;
        statusLabel.Text = "Đang giải nén và cài đặt...";

        bool createDesktop = desktopCheck.Checked;
        bool launchAfter = launchCheck.Checked;

        try
        {
            await Task.Run(() =>
            {
                string tempDir = Path.Combine(Path.GetTempPath(), "roms-print-agent-setup-" + Guid.NewGuid().ToString("N"));
                Directory.CreateDirectory(tempDir);
                try
                {
                    ExtractResource("ROMSPrintAgent.zip", Path.Combine(tempDir, "ROMSPrintAgent.zip"));
                    ExtractResource("install.cmd", Path.Combine(tempDir, "install.cmd"));
                    ExtractResource("uninstall.cmd", Path.Combine(tempDir, "uninstall.cmd"));

                    ProcessStartInfo psi = new ProcessStartInfo
                    {
                        FileName = "cmd.exe",
                        Arguments = "/c \"\"" + Path.Combine(tempDir, "install.cmd") + "\" " + (createDesktop ? "1" : "0") + "\"",
                        WorkingDirectory = tempDir,
                        CreateNoWindow = true,
                        UseShellExecute = false
                    };
                    using (Process p = Process.Start(psi))
                    {
                        p.WaitForExit();
                    }
                }
                finally
                {
                    try { Directory.Delete(tempDir, true); } catch { }
                }
            });

            progressBar.Visible = false;
            statusLabel.Text = "Cài đặt hoàn tất!";

            if (launchAfter)
            {
                string exePath = Path.Combine(installDir, "ROMS Print Agent.exe");
                Process.Start(new ProcessStartInfo
                {
                    FileName = exePath,
                    WorkingDirectory = installDir,
                    UseShellExecute = true
                });
            }
            else
            {
                MessageBox.Show("Đã cài đặt ROMS Print Agent thành công!", "Hoàn tất", MessageBoxButtons.OK, MessageBoxIcon.Information);
            }
            Close();
        }
        catch (Exception ex)
        {
            progressBar.Visible = false;
            installBtn.Enabled = true;
            cancelBtn.Enabled = true;
            statusLabel.Text = "Cài đặt thất bại.";
            MessageBox.Show("Lỗi cài đặt: " + ex.Message, "Lỗi", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }

    private static void ExtractResource(string name, string targetPath)
    {
        Assembly asm = Assembly.GetExecutingAssembly();
        using (Stream s = asm.GetManifestResourceStream(name))
        using (FileStream fs = File.Create(targetPath))
        {
            s.CopyTo(fs);
        }
    }

    [STAThread]
    static void Main()
    {
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);
        Application.Run(new SetupForm());
    }
}
