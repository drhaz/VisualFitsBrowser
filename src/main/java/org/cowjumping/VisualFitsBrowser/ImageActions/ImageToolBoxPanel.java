package org.cowjumping.VisualFitsBrowser.ImageActions;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Vector;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.VisualFitsBrowser.FileBrowserPanel;
import org.cowjumping.VisualFitsBrowser.VisualFitsBrowserApp;
import org.cowjumping.VisualFitsBrowser.util.FitsFileEntry;
import org.cowjumping.guiUtils.GUIConsts;
import org.cowjumping.guiUtils.MultiFlickPanel;
import org.cowjumping.guiUtils.SAMPUtilities;
import org.cowjumping.guiUtils.VariableGridLayout;
import org.cowjumping.guiUtils.RadialPlotComponent.OneDPlotModes;

/**
 * 
 * A panel that contains everything to act on a list of images.
 * 
 * @author harbeck
 *
 */

public class ImageToolBoxPanel extends JPanel implements OTAFileListListener {
	private static final Logger log = LogManager.getLogger(ImageToolBoxPanel.class);

	/**
	 * reference to file list
	 * 
	 */
	private FileBrowserPanel mBrowserPanel = null;

	/** A Panel for Action selectors. */
	JPanel ButtonPanel;

	/*
	 * Functional Panels come here
	 */

	public MultiFlickPanel myMultiPanel = null;

	// Actual items follow now:

	FITSHeaderInspection myImageInfoPanel = null;
	ImexamDisplay myImexamDisplay = null;
	private final ImexamController imexamController = new ImexamController(this);

	private static final String INFOPANEL = "INFOVIEW";
	private static final String IMEXAMPANEL = "IMEXAMVIEW";
	//private static final String DONUTPANEL = "DONUTVIEW";

	public ImageToolBoxPanel(FileBrowserPanel fbp) {

		super();
		this.setmBrowserPanel(fbp);

		BorderLayout mBorderLayout = new BorderLayout();
		this.setLayout(mBorderLayout);

		ButtonPanel = new JPanel();
		this.add(ButtonPanel, BorderLayout.WEST);

		myMultiPanel = new MultiFlickPanel();
		this.add(myMultiPanel, BorderLayout.EAST);

		this.fillButtonPanel(ButtonPanel);
		this.fillMultiPanelView();

	}

	/**
	 * private method to query the associated file browser panel for selected
	 * files. safeguards against a null filebrowserpanel. moving code into own
	 * procedure avoids the need to check for null in every single image action.
	 * 
	 * @return list of selected files. Could be empty, but will not be null.
	 */
	protected Vector<FitsFileEntry> getFBPSelected() {

		if (this.getmBrowserPanel() != null) {

			return this.getmBrowserPanel().getSelected();
		}
		return new Vector<FitsFileEntry>();
	}

	/**
	 * push a list of images into this Image toolbox
	 * 
	 * @param fileList
	 */
	public void pushFileSelection(Vector<FitsFileEntry> fileList) {

		if (this.myMultiPanel.getTopComponent().equals(INFOPANEL) && fileList != null && fileList.size() == 1) {
			this.myImageInfoPanel.setImageList(fileList);
			return;

		}
	}

	public void pushImageBufferSelection(Vector<ImageContainer> imageList) {
		if (this.myMultiPanel.getTopComponent().equals(IMEXAMPANEL) && imageList != null && imageList.size() == 1) {

			String key = imexamController.getLastKey();
			if (key == null) {
				this.myImexamDisplay.repeatStarPlotMode();
			} else if (key.equalsIgnoreCase("r")) {
				this.myImexamDisplay.setOneDPlotMode(OneDPlotModes.RADIAL);
			} else if (key.equalsIgnoreCase("x")) {
				this.myImexamDisplay.setOneDPlotMode(OneDPlotModes.LINE_X);
			} else if (key.equalsIgnoreCase("y")) {
				this.myImexamDisplay.setOneDPlotMode(OneDPlotModes.LINE_Y);
			} else if (key.equalsIgnoreCase("v")) {
				double[] v = imexamController.getLastVector();
				this.myImexamDisplay.setOneDPlotMode(OneDPlotModes.VECTOR);
				this.myImexamDisplay.setVector(v[0], v[1], v[2], v[3]);
			} else {
				this.myImexamDisplay.repeatStarPlotMode();
			}

			this.myImexamDisplay.setImageContainer(imageList);
			return;
		}

	}

	/**
	 * Show a message in the imexam display, if it is showing, e.g. that a key press could not be evaluated.
	 */
	public void pushImexamMessage(final String message) {
		SwingUtilities.invokeLater(new Runnable() {
			public void run() {
				if (myMultiPanel.getTopComponent().equals(IMEXAMPANEL)) {
					myImexamDisplay.showMessage(message);
				}
			}
		});
	}

	/** Handles ds9 imexam key presses for the imexam display. */
	public ImexamController getImexamController() {
		return imexamController;
	}

	/**
	 * Create the Button Panel context for VisualFitsBrowser use
	 * 
	 * @param ButtonPanel
	 */

	private void fillButtonPanel(JPanel ButtonPanel) {

		// Generate Image Info Panel
		JButton generateHeader = new JButton("Image Header");
		generateHeader.addActionListener(new ActionListener() {

			public void actionPerformed(ActionEvent arg0) {

				Vector<FitsFileEntry> fileList = ImageToolBoxPanel.this.getFBPSelected();
				myMultiPanel.setTopComponent(INFOPANEL);
				myImageInfoPanel.setMode(FITSHeaderInspection.MODE_FITSHEADER);
				if (fileList != null && fileList.size() > 0) {

					myImageInfoPanel.setImageList(fileList);

				} else {
					log.debug("No file list or empty file list for image header display.");
				}

			}

		});

		JButton imexamDS9 = new JButton("Imexam");
		imexamDS9.addActionListener(new ActionListener() {

			public void actionPerformed(ActionEvent arg0) {

				ImexamController.requestKeyPress();
				myMultiPanel.setTopComponent(IMEXAMPANEL);

			}

		});

		GridLayout ButtonPanelLayout = new VariableGridLayout(12, 1);
		ButtonPanelLayout.setColumns(1);
		ButtonPanelLayout.setRows(19);
		ButtonPanelLayout.setHgap(5);
		ButtonPanelLayout.setVgap(5);

		ButtonPanel.setLayout(ButtonPanelLayout);
		ButtonPanel.setBackground(new java.awt.Color(196, 196, 217));

		JLabel ImageTitleLabel = new JLabel("Actions:");
		ImageTitleLabel.setFont(GUIConsts.InformationFont);

		ButtonPanel.add(ImageTitleLabel);

		ButtonPanel.add(generateHeader);
		ButtonPanel.add(imexamDS9);

		ButtonPanel.add(Box.createVerticalGlue());

		ButtonPanel.setMaximumSize(ButtonPanel.getMinimumSize());

	}

	private void fillMultiPanelView() {

		myImageInfoPanel = new FITSHeaderInspection();
		myImageInfoPanel.setName(INFOPANEL);
		myMultiPanel.add(myImageInfoPanel);

		myImexamDisplay = new ImexamDisplay();
		myImexamDisplay.setName(IMEXAMPANEL);
		myMultiPanel.add(myImexamDisplay);
	}

	public FileBrowserPanel getmBrowserPanel() {
		return mBrowserPanel;
	}

	public void setmBrowserPanel(FileBrowserPanel mBrowserPanel) {
		this.mBrowserPanel = mBrowserPanel;
	}

	public static void main(String args[]) {
		JFrame f = new JFrame();
		ImageToolBoxPanel tbx = new ImageToolBoxPanel(null);
		f.add(tbx);
		f.pack();
		f.setVisible(true);

	}

}
