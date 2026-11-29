
package com.quickmart.pos;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

final class ProductPhoto extends JPanel {

    private static final int PHOTO_SIZE = 600;
    private static final long MAX_FILE_SIZE = 20_000_000L;

    private final JLabel thumbnail = new JLabel("No photo", SwingConstants.CENTER);
    private final JButton remove = new JButton("Remove");

    private byte[] jpeg;
    private boolean changed;

    ProductPhoto(byte[] jpeg) {
        super(new BorderLayout(6, 6));

        this.jpeg = jpeg;

        thumbnail.setPreferredSize(new Dimension(180, 150));
        thumbnail.setOpaque(true);
        thumbnail.setBackground(Color.WHITE);
        thumbnail.setBorder(BorderFactory.createLineBorder(new Color(220, 220, 220)));

        add(thumbnail, BorderLayout.CENTER);

        JButton upload = new JButton("Upload Photo");

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        controls.add(upload);
        controls.add(remove);

        add(controls, BorderLayout.SOUTH);

        upload.addActionListener(event -> upload());
        remove.addActionListener(event -> setPhoto(null));

        refresh();
    }

    byte[] jpeg() {
        return jpeg;
    }

    boolean changed() {
        return changed;
    }

    private void refresh() {
        ImageIcon image = icon(jpeg, 130);

        thumbnail.setIcon(image);
        thumbnail.setText(image == null ? "No photo" : "");

        remove.setEnabled(jpeg != null);
    }

    private void setPhoto(byte[] jpeg) {
        this.jpeg = jpeg;
        changed = true;
        refresh();
    }

    private void upload() {
        JFileChooser chooser = new JFileChooser();

        chooser.setDialogTitle("Choose Product Photo");
        chooser.setFileFilter(
                new FileNameExtensionFilter(
                        "Image Files (JPG, JPEG, PNG)",
                        "jpg", "jpeg", "png"
                )
        );

        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File file = chooser.getSelectedFile();

        preparePhoto(() -> readImage(file));
    }

    private BufferedImage readImage(File file) throws IOException {
        if (Files.size(file.toPath()) > MAX_FILE_SIZE) {
            throw new IOException("Choose an image smaller than 20 MB.");
        }

        try (var input = ImageIO.createImageInputStream(file)) {

            if (input == null) {
                throw new IOException("Could not read the selected image.");
            }

            var readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                throw new IOException("Please choose a valid JPG or PNG image.");
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(input, true, true);

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                if (width <= 0 || height <= 0) {
                    throw new IOException("Invalid image dimensions.");
                }

                int maxSide = Math.max(width, height);
                int sampleSize = Math.max(1, (maxSide + 1599) / 1600);

                var options = reader.getDefaultReadParam();
                options.setSourceSubsampling(sampleSize, sampleSize, 0, 0);

                BufferedImage image = reader.read(0, options);

                if (image == null) {
                    throw new IOException("Could not decode the selected image.");
                }

                return image;

            } finally {
                reader.dispose();
            }
        }
    }

    private void preparePhoto(PhotoInput input) {

        JDialog progress = new JDialog(
                SwingUtilities.getWindowAncestor(this),
                "Preparing Photo",
                Dialog.ModalityType.APPLICATION_MODAL
        );

        progress.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

        JLabel message = new JLabel("  Preparing your product photo...  ");
        message.setBorder(BorderFactory.createEmptyBorder(14, 12, 14, 12));

        progress.add(message);
        progress.pack();
        progress.setLocationRelativeTo(this);

        SwingWorker<ProcessedPhoto, Void> worker = new SwingWorker<>() {

            @Override
            protected ProcessedPhoto doInBackground() throws Exception {

                BufferedImage source = input.read();

                BufferedImage original = onWhiteCanvas(source);

                try {
                    BufferedImage foreground = PhotoBackground.remove(source);

                    if (foreground != null) {
                        BufferedImage whiteBackground = onWhiteCanvas(foreground);

                        return new ProcessedPhoto(
                                original,
                                whiteBackground,
                                "The background has been removed successfully."
                        );
                    }

                } catch (Exception | LinkageError ex) {
                    // Keep the original image if background removal fails.
                }

                return new ProcessedPhoto(
                        original,
                        null,
                        "Automatic background removal was unavailable. You can still use the image on a white background."
                );
            }

            @Override
            protected void done() {
                progress.dispose();
            }
        };

        worker.execute();
        progress.setVisible(true);

        try {
            ProcessedPhoto result = worker.get();

            boolean backgroundRemoved = result.foreground() != null;

            BufferedImage preview = backgroundRemoved
                    ? result.foreground()
                    : result.original();

            JPanel previewPanel = new JPanel(new BorderLayout(8, 8));

            JLabel imageLabel = new JLabel(
                    new ImageIcon(resize(
                            preview,
                            260,
                            260,
                            BufferedImage.TYPE_INT_RGB
                    )),
                    SwingConstants.CENTER
            );

            imageLabel.setOpaque(true);
            imageLabel.setBackground(Color.WHITE);
            imageLabel.setBorder(
                    BorderFactory.createLineBorder(new Color(220, 220, 220))
            );

            previewPanel.add(imageLabel, BorderLayout.CENTER);

            JLabel status = new JLabel(
                    result.message(),
                    SwingConstants.CENTER
            );

            previewPanel.add(status, BorderLayout.SOUTH);

            String acceptText = backgroundRemoved
                    ? "Use White Background"
                    : "Use Image";

            Object[] buttons = {
                    acceptText,
                    "Cancel"
            };

            int choice = JOptionPane.showOptionDialog(
                    this,
                    previewPanel,
                    "Product Photo Preview",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE,
                    null,
                    buttons,
                    acceptText
            );

            if (choice == 0) {
                setPhoto(toJpeg(preview));
            }

        } catch (Exception ex) {

            Throwable cause = ex.getCause() == null
                    ? ex
                    : ex.getCause();

            JOptionPane.showMessageDialog(
                    this,
                    "Could not prepare the selected photo:\n"
                            + cause.getMessage(),
                    "Product Photo",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    /**
     * Places an image in the center of a square white canvas.
     * The image keeps its original proportions.
     */
    static BufferedImage onWhiteCanvas(BufferedImage image) {

        BufferedImage result = new BufferedImage(
                PHOTO_SIZE,
                PHOTO_SIZE,
                BufferedImage.TYPE_INT_RGB
        );

        Graphics2D graphics = result.createGraphics();

        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, PHOTO_SIZE, PHOTO_SIZE);

        graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC
        );

        graphics.setRenderingHint(
                RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY
        );

        graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
        );

        double scale = (PHOTO_SIZE - 32.0)
                / Math.max(image.getWidth(), image.getHeight());

        int width = Math.max(
                1,
                (int) Math.round(scale * image.getWidth())
        );

        int height = Math.max(
                1,
                (int) Math.round(scale * image.getHeight())
        );

        int x = (PHOTO_SIZE - width) / 2;
        int y = (PHOTO_SIZE - height) / 2;

        graphics.drawImage(image, x, y, width, height, null);

        graphics.dispose();

        return result;
    }

    static ImageIcon icon(byte[] jpeg, int size) {

        if (jpeg == null) {
            return null;
        }

        try {
            BufferedImage image = ImageIO.read(
                    new ByteArrayInputStream(jpeg)
            );

            if (image == null) {
                return null;
            }

            return new ImageIcon(
                    resize(
                            image,
                            size,
                            size,
                            BufferedImage.TYPE_INT_RGB
                    )
            );

        } catch (IOException ex) {
            return null;
        }
    }

    static byte[] toJpeg(BufferedImage image) throws IOException {

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        if (!ImageIO.write(image, "jpeg", output)) {
            throw new IOException("JPEG encoding unavailable.");
        }

        return output.toByteArray();
    }

    static BufferedImage resize(
            BufferedImage source,
            int width,
            int height,
            int type
    ) {

        BufferedImage result = new BufferedImage(width, height, type);

        Graphics2D graphics = result.createGraphics();

        if (type == BufferedImage.TYPE_INT_RGB) {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
        }

        graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC
        );

        graphics.setRenderingHint(
                RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY
        );

        graphics.drawImage(source, 0, 0, width, height, null);

        graphics.dispose();

        return result;
    }

    @FunctionalInterface
    private interface PhotoInput {
        BufferedImage read() throws IOException;
    }

    private record ProcessedPhoto(
            BufferedImage original,
            BufferedImage foreground,
            String message
    ) {}
}
