package org.cowjumping.VisualFitsBrowser;

import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.CommandLineParser;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.help.HelpFormatter;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.astrogrid.samp.Response;
import org.astrogrid.samp.client.HubConnection;
import org.astrogrid.samp.client.ResponseHandler;
import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.VisualFitsBrowser.ImageActions.ImageToolBoxPanel;
import org.cowjumping.VisualFitsBrowser.ImageActions.ImexamController;
import org.cowjumping.VisualFitsBrowser.util.Filelist2Latex;
import org.cowjumping.VisualFitsBrowser.util.FitsFileEntry;
import org.cowjumping.guiUtils.GUIConsts;
import org.cowjumping.guiUtils.Preferences;
import org.cowjumping.guiUtils.Ds9Process;
import org.cowjumping.guiUtils.SAMPUtilities;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.Properties;
import java.util.StringTokenizer;
import java.util.Vector;

@SuppressWarnings("serial")
public class VisualFitsBrowserApp extends JFrame {

    private final static Logger myLogger = LogManager.getLogger(VisualFitsBrowserApp.class);

    private final static String PROP_WINDOWLOCATION_ROOT = VisualFitsBrowserApp.class.getCanonicalName()
            + ".WindowLocation";
    private final static String PROP_WINDOWLOCATION_TOOLBOX = VisualFitsBrowserApp.class.getCanonicalName()
            + ".ToolsBoxWindowLocation";
    /** Width of the main window; its height follows from the table. */
    private final static String PROP_WINDOWWIDTH = PROP_WINDOWLOCATION_ROOT + ".width";
    private final static String PROP_SHOWUTILITIES = VisualFitsBrowserApp.class.getCanonicalName() + ".SHOWUTILITIES";

    private final static String PROP_AUTODISPLAY = VisualFitsBrowserApp.class.getCanonicalName() + ".AUTODISPLAY";
    private final static String PROP_DS9EXEC = VisualFitsBrowserApp.class.getCanonicalName() + ".DS9EXEC";
    private final static String PROP_TERMINATEDS9 = VisualFitsBrowserApp.class.getCanonicalName() + ".TERMINATEDS9ONEXIT";
    private final static String PROP_BEEPONNEWIMAGE = VisualFitsBrowserApp.class.getCanonicalName() + ".BEEPONNEWIMAGE";

    /** Where the user documentation (built from docs/ in the repository) is published. */
    final static String DOCUMENTATION_URL = "https://drhaz.github.io/VisualFitsBrowser/";

    /**
     * Class to Manage & Display image directory
     */
    private static FileBrowserPanel mBrowserPanel;
    private static ImageToolBoxPanel mToolBoxPanel = null;
    private static JFrame ToolBoxFrame = null;

    /**
     * A singleton file browser application
     */
    public static VisualFitsBrowserApp theFileBrowserApp = null;

    private static boolean showUtilities = true;

    /** Set once {@link #onExit()} has run, so that settings are saved and resources closed only once. */
    private boolean exited = false;

    /** Directory given on the command line; null to open the last directory. */
    private static File startDirectory = null;

    private VisualFitsBrowserApp() {

        super("VisualFitsBrowser " + getVersion());
        theFileBrowserApp = this;

        // Get a saved parameter instance for this application.
        Preferences.initPreferences("VisualFitsBrowserApp");

        /*
         * Build the GUI: Basic Layout: three vertical panels from left to right
         */
        BorderLayout mBorderLayout = new BorderLayout();
        this.setLayout(mBorderLayout);

        VisualFitsBrowserApp.mToolBoxPanel = new ImageToolBoxPanel(null);
        
        FileBrowserPanel fbp = new FileBrowserPanel(VisualFitsBrowserApp.mToolBoxPanel, startDirectory);
        VisualFitsBrowserApp.setmBrowserPanel(fbp);

        this.add(getmBrowserPanel(), BorderLayout.CENTER);
        VisualFitsBrowserApp.mToolBoxPanel.setmBrowserPanel(mBrowserPanel);
        VisualFitsBrowserApp.ToolBoxFrame = new JFrame("Fits ToolBox");
        VisualFitsBrowserApp.ToolBoxFrame.getContentPane().add(VisualFitsBrowserApp.mToolBoxPanel);
        VisualFitsBrowserApp.ToolBoxFrame.pack();

        /*
         * Define the MenuBar
         */

        this.setJMenuBar(createTheMenu());

        /*
         * Ensure graceful handling of window close events
         */
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                myLogger.info("Closing down Directory Listener");
                onExit();
                System.exit(0);
            }
        });

        /*
         * Finally, restore window location and some look and feel fine-tuning
         */
        Preferences.thePreferences.restoreWindowLocation(this, PROP_WINDOWLOCATION_ROOT);
        Preferences.thePreferences.restoreWindowLocation(this.ToolBoxFrame, this.PROP_WINDOWLOCATION_TOOLBOX);

        getContentPane().setBackground(new java.awt.Color(198, 206, 217));
        try {
            Thread.sleep(20);
        } catch (InterruptedException e1) {
            myLogger.error(e1);
        }

        pack();
        restoreWindowWidth();
        setVisible(true);

        this.setShowUtiltiies(
                Boolean.parseBoolean(Preferences.thePreferences.getProperty(PROP_SHOWUTILITIES, "false")));

        /*
         * Save settings however the program ends, including Command-Q on macOS, which exits the JVM without
         * closing the window.
         */
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            public void run() {
                onExit();
            }
        }, "VisualFitsBrowser shutdown"));

    }

    /** True if the ds9 that VisualFitsBrowser started is to be terminated when VisualFitsBrowser exits. */
    private static boolean isTerminateDs9OnExit() {
        return Boolean.parseBoolean(Preferences.thePreferences.getProperty(PROP_TERMINATEDS9, "false"));
    }

    /** Set the main window to the width saved at the last exit, if any. */
    private void restoreWindowWidth() {
        String saved = Preferences.thePreferences.getProperty(PROP_WINDOWWIDTH, "");
        if (saved.trim().isEmpty())
            return;
        try {
            int width = Integer.parseInt(saved.trim());
            if (width > 0)
                setSize(width, getHeight());
        } catch (NumberFormatException e) {
            myLogger.warn("Invalid " + PROP_WINDOWWIDTH + " " + saved + ", using default window width");
        }
    }

    /**
     * Enable or disable display of the toolbox section right of the list.
     *
     * @param show
     */

    private void setShowUtiltiies(boolean show) {

        Preferences.thePreferences.setProperty(PROP_SHOWUTILITIES, show + "");
        VisualFitsBrowserApp.showUtilities = show;
        if (VisualFitsBrowserApp.ToolBoxFrame != null) {

            VisualFitsBrowserApp.ToolBoxFrame.setVisible(show);
        }

    }

    private void setBeepOnNewImage (boolean beepOn) {
        Preferences.thePreferences.setProperty(PROP_BEEPONNEWIMAGE, beepOn + "");
        // TODO: Implement the functionality to enable or disable beep on new image.
    }

    private JMenuBar createTheMenu() {

        JMenuBar theMenu = new JMenuBar();

        JMenu menu = new JMenu("File");
        JMenuItem menuItem;

        menu.getAccessibleContext().setAccessibleDescription("File Menu");
        theMenu.add(menu);

        {
            menuItem = new JMenuItem("Change Directory ...", KeyEvent.VK_L);
            menuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_L, ActionEvent.ALT_MASK));
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().selectNewDirectory();
                }
            });

            menu.add(menuItem);
        }

        {
            menuItem = new JMenuItem("Reload Directory", KeyEvent.VK_R);
            menuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_R, ActionEvent.ALT_MASK));
            menu.add(menuItem);
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().reload();
                }
            });
        }

        {
            menuItem = new JMenuItem("Send all selected to ds9", KeyEvent.VK_A);
            menuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_A, ActionEvent.ALT_MASK));
            menu.add(menuItem);
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().sendAllSelectedtods9();
                }
            });
        }

        {
            menuItem = new JMenuItem("Send all selected to clipboard", KeyEvent.VK_A);
            menuItem.setAccelerator(
                    KeyStroke.getKeyStroke(KeyEvent.VK_C, ActionEvent.CTRL_MASK + ActionEvent.SHIFT_MASK));
            menu.add(menuItem);
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().sendAllSelectedToClipBoard();
                }
            });
        }

        menu.add(new JSeparator());

        {
            menuItem = new JCheckBoxMenuItem("Show ToolBox");
            menuItem.setSelected(
                    Boolean.parseBoolean(Preferences.thePreferences.getProperty(PROP_SHOWUTILITIES, "false")));

            menu.add(menuItem);
            menuItem.addItemListener(new ItemListener() {

                public void itemStateChanged(ItemEvent e) {
                    boolean show = ((JCheckBoxMenuItem) e.getSource()).getState();
                    setShowUtiltiies(show);

                }

            });
        }

        {
            menuItem = Filelist2Latex.getPDFLogFileMenuItem(this.mBrowserPanel);
            menu.add(menuItem);
        }

        {
            menuItem = new JCheckBoxMenuItem("Auto display new image in ds9");
            menuItem.setSelected(
                    Boolean.parseBoolean(Preferences.thePreferences.getProperty(PROP_AUTODISPLAY, "false")));
            if (this.getmBrowserPanel() != null)
                getmBrowserPanel().autoLoadImageToListener = Boolean
                        .parseBoolean(Preferences.thePreferences.getProperty(PROP_AUTODISPLAY, "false"));

            menuItem.addItemListener(new ItemListener() {

                public void itemStateChanged(ItemEvent e) {
                    boolean auto = ((JCheckBoxMenuItem) e.getSource()).getState();
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().autoLoadImageToListener = auto;

                    Preferences.thePreferences.setProperty(PROP_AUTODISPLAY, auto + "");
                }

            });
            menu.add(menuItem);
        }

        {
            menuItem = new JCheckBoxMenuItem("Terminate ds9 on exit");
            menuItem.setToolTipText("When VisualFitsBrowser exits, also end the ds9 it started. "
                    + "A ds9 started in another way is left running.");
            menuItem.setSelected(isTerminateDs9OnExit());
            menuItem.addItemListener(new ItemListener() {
                public void itemStateChanged(ItemEvent e) {
                    boolean terminate = ((JCheckBoxMenuItem) e.getSource()).getState();
                    Preferences.thePreferences.setProperty(PROP_TERMINATEDS9, terminate + "");
                }
            });
            menu.add(menuItem);
        }

        menu.add(new JSeparator());

        {
            menuItem = new JMenuItem("Exit", KeyEvent.VK_X);
            menuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Q, ActionEvent.ALT_MASK));
            menu.add(menuItem);
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    onExit();
                    System.exit(0);
                }
            });
        }

        menu = new JMenu("Display");
        menu.getAccessibleContext().setAccessibleDescription("Display Menu");
        theMenu.add(menu);

        {
            menuItem = new JCheckBoxMenuItem("Hide .fits suffix");
            menuItem.setToolTipText("Show file names without their .fits or .fits.fz suffix");
            menuItem.setSelected(getmBrowserPanel() != null && getmBrowserPanel().isHideFitsSuffix());
            menuItem.addItemListener(new ItemListener() {

                public void itemStateChanged(ItemEvent e) {
                    boolean hide = ((JCheckBoxMenuItem) e.getSource()).getState();
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().setHideFitsSuffix(hide);
                }

            });
            menu.add(menuItem);
        }

        {
            menuItem = new JCheckBoxMenuItem("Shorten long text in the middle");
            menuItem.setToolTipText("Replace the middle of an OBJECT, extra column or comment value too long for its "
                    + "column with an ellipsis (\u2026) instead of cutting it at the end, so its start and end stay "
                    + "visible");
            menuItem.setSelected(getmBrowserPanel() != null && getmBrowserPanel().isMiddleEllipsis());
            menuItem.addItemListener(new ItemListener() {

                public void itemStateChanged(ItemEvent e) {
                    boolean middle = ((JCheckBoxMenuItem) e.getSource()).getState();
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().setMiddleEllipsis(middle);
                }

            });
            menu.add(menuItem);
        }

        {
            menuItem = new JMenuItem("Extra column keyword ...");
            menuItem.setToolTipText("Choose the FITS keyword shown in the extra column");
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().chooseExtraKeyword();
                }
            });
            menu.add(menuItem);
        }

        {
            menuItem = new JMenuItem("Reset column widths");
            menuItem.setToolTipText("Go back to the default widths of the table columns");
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().resetColumnWidths();
                }
            });
            menu.add(menuItem);
        }

        menu.add(new JSeparator());

        {
            menuItem = new JCheckBoxMenuItem("Vegan icons");
            menuItem.setToolTipText("Show wheat and bread instead of a cow and minced meat for raw and processed data");
            menuItem.setSelected(getmBrowserPanel() != null && getmBrowserPanel().isVeganIcons());
            menuItem.addItemListener(new ItemListener() {

                public void itemStateChanged(ItemEvent e) {
                    boolean vegan = ((JCheckBoxMenuItem) e.getSource()).getState();
                    if (getmBrowserPanel() != null)
                        getmBrowserPanel().setVeganIcons(vegan);
                }

            });
            menu.add(menuItem);
        }

        menu = new JMenu("LogSheets");
        menu.getAccessibleContext().setAccessibleDescription("Logsheets Menu");


        {
            menuItem = new JMenuItem("Create Logsheets", KeyEvent.VK_P);
            menuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_P, ActionEvent.ALT_MASK));
            menu.add(menuItem);
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (getmBrowserPanel() != null && getmBrowserPanel().getNumberOfEntries() > 0) {
                        // mBrowserPanel.print();

                        String fName = "Log_" + new File(getmBrowserPanel().mRootDirectoryString).getName();
                        fName = fName.replaceAll("\\.", "") + ".tex";
                        Filelist2Latex.writeFileList2Latex(getmBrowserPanel().mRootDirectoryString,
                                getmBrowserPanel().getImageList(), "/tmp/" + fName);
                        Filelist2Latex.processLatex("/tmp/", fName);
                        Filelist2Latex.processLatex("/tmp/", fName);
                        Filelist2Latex.openLatexPDF("/tmp/" + fName.replace("tex", "pdf"));
                    } else {
                        myLogger.info("Cannot generate Latex logsheet since there is no viable filelist");
                    }
                }
            });
        }

        menu = new JMenu("Help");
        menu.getAccessibleContext().setAccessibleDescription("Help Menu");
        theMenu.add(menu);

        {
            menuItem = new JMenuItem("Documentation");
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    openDocumentation();
                }
            });
            menu.add(menuItem);
        }

        {
            menuItem = new JMenuItem("About VisualFitsBrowser");
            menuItem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    JOptionPane.showMessageDialog(VisualFitsBrowserApp.this,
                            "VisualFitsBrowser " + getVersion() + "\n" +
                                    "(c) 2017-2025 Daniel Harbeck, cowjumping.net\n\n" +
                                    "Documentation: " + DOCUMENTATION_URL,
                            "About VisualFitsBrowser", JOptionPane.INFORMATION_MESSAGE,
                            GUIConsts.getIcon("/resources/icons/cow_jumper_logo.png", 128));
                }
            });
            menu.add(menuItem);
        }

        // JMenu debugMenu = GUIConsts.getDebugMenu();
        // theMenu.add(debugMenu);

        theMenu.add(Box.createHorizontalGlue());

        final JLabel ds9Label = new JLabel("DS9  ");
        ds9Label.setToolTipText("Launch a new instance of ds9, if available.");
        theMenu.add(ds9Label);
        ds9Label.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                super.mouseClicked(e);
                if (e.getClickCount() == 2) {
                    if (!ds9Label.isEnabled()) {
                        ds9Label.setEnabled(true);
                        SAMPUtilities.launchds9(
                                Preferences.thePreferences.getProperty(PROP_DS9EXEC, SAMPUtilities.searchds9Binary()));
                    }
                }
            }
        });

        // final JLabel fileWatch = new JLabel("Files watched: " + 0);
        // theMenu.add(fileWatch);

        final JLabel memorylabel = new JLabel("  "); 
        theMenu.add(memorylabel);

        final JProgressBar mProgressBar = new JProgressBar(0, 1000);
        mProgressBar.setStringPainted(true);

        mProgressBar.setMaximumSize(new Dimension(100, mProgressBar.getPreferredSize().height));
        theMenu.add(mProgressBar);

        // Poll ds9 availability and free disk space in the background: the SAMP query and the file system
        // calls can block. The results are applied to the Swing components on the event thread.
        Thread t = new Thread(new Runnable() {

            public void run() {

                while (!Thread.currentThread().isInterrupted()) {

                    final boolean ds9Status = SAMPUtilities.isClientAvailable(SAMPUtilities.DS9IDString);
                    final long ds9Pid = Ds9Process.getPid();

                    FileBrowserPanel panel = getmBrowserPanel();
                    File dir = panel != null ? panel.mRootDirectory : null;
                    final long free = dir != null ? dir.getFreeSpace() : 0;
                    final long total = dir != null ? dir.getTotalSpace() : 0;

                    SwingUtilities.invokeLater(new Runnable() {
                        public void run() {
                            ds9Label.setEnabled(ds9Status);
                            if (ds9Pid > 0)
                                ds9Label.setToolTipText("ds9 started by VisualFitsBrowser is running (pid " + ds9Pid
                                        + ").");
                            else if (ds9Status)
                                ds9Label.setToolTipText("ds9 is connected.");
                            else
                                ds9Label.setToolTipText("Double-click to launch ds9.");

                            // getTotalSpace() is 0 if the directory does not exist or cannot be queried.
                            if (total > 0) {
                                int progress = (int) ((double) (total - free) / total * 1000);
                                mProgressBar.setValue(progress);
                                if (progress < 800)
                                    mProgressBar.setForeground(GUIConsts.GoodStatusBackgroundColor);
                                else
                                    mProgressBar.setForeground(GUIConsts.WarnStatusBackgroundColor);
                                mProgressBar.setString(String.format("%6.2f TB free", free / 1000. / 1000 / 1000 / 1000));
                            }
                        }
                    });

                    try {
                        Thread.sleep(5000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }

        });
        t.setName("Status Display Thread");
        t.setDaemon(true);
        t.start();

        return theMenu;

    }

    /**
     * Open the online documentation in the system web browser. If no browser can be launched (e.g., on some
     * Linux desktops), show the URL so the user can copy it.
     */
    private void openDocumentation() {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(DOCUMENTATION_URL));
                return;
            }
        } catch (Exception e) {
            myLogger.warn("Could not open web browser for documentation", e);
        }
        JTextField urlField = new JTextField(DOCUMENTATION_URL);
        urlField.setEditable(false);
        JOptionPane.showMessageDialog(this, new Object[]{"The documentation is available at:", urlField},
                "Documentation", JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Save settings, terminate ds9 if so set, and shut down. Called by File → Exit and on closing the window, and
     * again by the shutdown hook; only the first call does anything.
     */
    private synchronized void onExit() {
        if (exited)
            return;
        exited = true;

        // Settings first, so that they are saved even if shutting down SAMP takes long.
        Preferences.thePreferences.storeWindowLocation(this, PROP_WINDOWLOCATION_ROOT);
        Preferences.thePreferences.setProperty(PROP_WINDOWWIDTH, getWidth() + "");
        if (getmBrowserPanel() != null)
            getmBrowserPanel().saveColumnWidths();
        Preferences.thePreferences.storeWindowLocation(VisualFitsBrowserApp.ToolBoxFrame, PROP_WINDOWLOCATION_TOOLBOX);
        Preferences.thePreferences.save();
        if (isTerminateDs9OnExit())
            Ds9Process.terminate();
        SAMPUtilities.onExit();
        FitsFileEntry.onExit(); // this shuts down the user comment database
    }

    private static void initSampHub() {

        SAMPUtilities.initHubConnector("VisualFitsBrowser", "VisualFitsBrowser: FITS file browser & image analysis tool.", true);

        // imexam
        SAMPUtilities.getHubConnector().addResponseHandler(new ResponseHandler() {
            @Override
            public boolean ownsTag(String s) {
                if (s.toLowerCase().contentEquals("imexam")) {
                    return true;
                }

                if (s.toLowerCase().contentEquals("imagecutout")) {
                    return true;
                }

                return false;
            }

            @Override
            public void receiveResponse(HubConnection hubConnection, String responderID, String tag, Response msg)
                    throws Exception {

                if (msg.isOK()) {

                    String result = (String) msg.getResult().toString();
                    myLogger.info(String.format("Message has responderid %s, tag %s", responderID, tag));

                    if (tag.equalsIgnoreCase("imexam"))
                        mToolBoxPanel.getImexamController().handleReply((String) msg.getResult().get("value"));

                    if (tag.equalsIgnoreCase("imagecutout"))

                        try {
                            String url = (String) msg.getResult().get("url");
                            BufferedReader reader = new BufferedReader(
                                    new InputStreamReader(new URL(url).openStream()));

                            ImageContainer im = new ImageContainer(reader);
                            if (im.rawImageBuffer != null) {
                                Vector<ImageContainer> v = new Vector<ImageContainer>();
                                v.add(im);
                                mToolBoxPanel.pushImageBufferSelection(v);
                            } else {
                                mToolBoxPanel.pushImexamMessage("Could not read the image cutout from ds9.");
                            }
                        } catch (Exception e) {
                            myLogger.error(
                                    "Something wrong with response for imexam: cannot get all the tokens " + result, e);
                        } finally {
                            ImexamController.requestKeyPress();
                        }

                } else {
                    myLogger.warn(String.format("ds9 reports an error for %s: %s", tag,
                            msg.getErrInfo() == null ? "(no details)" : msg.getErrInfo().getErrortxt()));
                }

            }
        });

    }

    private static void parseArgs(String[] args) {
        Options options = new Options();

        options.addOption("debug", false, "write debug messages to the console");
        options.addOption("h", false, "show help");
        CommandLineParser parser = new DefaultParser();
        try {
            CommandLine cmd = parser.parse(options, args);

            if (cmd.hasOption("h")) {
                try {
                    HelpFormatter.builder().setShowSince(false).get().printHelp(
                            "java -jar VisualFitsBrowser-<version>-jar-with-dependencies.jar [options] [directory]",
                            "Opens the given directory, or else the directory opened last.", options, null, false);
                } catch (java.io.IOException e) {
                    System.err.println("Could not print the help: " + e.getMessage());
                }
                System.exit(0);
            }

            if (cmd.hasOption("debug")) {

                LoggerContext context = (LoggerContext) LogManager.getContext(false);
                Configuration config = context.getConfiguration();
                LoggerConfig rootConfig = config.getLoggerConfig(LogManager.ROOT_LOGGER_NAME);
                rootConfig.setLevel(Level.DEBUG);
                // Loggers created before this point (static fields) only see the new level after an update.
                context.updateLoggers();
            }

            if (cmd.getArgs().length > 0) {
                startDirectory = new File(cmd.getArgs()[0]);
            }

        } catch (Exception e) {
            myLogger.warn("Command line parsing error: " + e.getMessage());

        }

    }

    public static void main(String[] args) {

        LoggerContext context = (org.apache.logging.log4j.core.LoggerContext) LogManager.getContext(false);
        try {
            context.setConfigLocation(VisualFitsBrowserApp.class.getClassLoader()
                    .getResource("resources/log4j2.xml").toURI());
        } catch (Exception e) {
            myLogger.warn("Error while configuring log4j 2", e);
        }

        parseArgs(args);

        GUIConsts.setLookAndFeel();

        System.out.println("VisualFitsBrowser Version " + getVersion());
        System.out.println("(c) 2017-2025 Daniel Harbeck, cowjumping.org");
        System.out.println("Starting Samp Interface ...");
        initSampHub();

        System.out.println("Starting Directory Browser & Listener ...");
        @SuppressWarnings("unused")
        VisualFitsBrowserApp b = new VisualFitsBrowserApp();

        System.out.println("Registering functions with SAMP ...");

        SAMPUtilities.getHubConnector().declareSubscriptions(SAMPUtilities.getHubConnector().computeSubscriptions());

        System.out.println("File Browser is up and running.");

    }

    public static FileBrowserPanel getmBrowserPanel() {
        return mBrowserPanel;
    }

    public static void setmBrowserPanel(FileBrowserPanel mBrowserPanel) {
        VisualFitsBrowserApp.mBrowserPanel = mBrowserPanel;
    }

    class StreamGobbler extends Thread {
        InputStream is;
        String type;

        StreamGobbler(InputStream is, String type) {
            this.is = is;
            this.type = type;
        }

        public void run() {
            try {
                InputStreamReader isr = new InputStreamReader(is);
                BufferedReader br = new BufferedReader(isr);
                String line = null;
                while ((line = br.readLine()) != null) {
                    if (type.matches("stderr"))
                        myLogger.error(line);
                    if (type.matches("stdout"))
                        myLogger.debug(line);
                }
            } catch (IOException ioe) {
                ioe.printStackTrace();
            }
        }
    }

    private static String getVersion() {

        String v = "";
        try {
            InputStream i = VisualFitsBrowserApp.class.getResourceAsStream("/resources/properties");
            if (i == null) {
                myLogger.warn("Could not read version file.");
                return v;
            }
            java.util.Properties p = new Properties();
            p.load(i);
            v = p.getProperty("version");
        } catch (Exception e) {
            myLogger.error("While reading version number: ", e);
        }

        return v;
    }
}
