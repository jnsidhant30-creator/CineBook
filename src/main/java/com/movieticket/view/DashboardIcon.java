package com.movieticket.view;

import java.awt.*;
import javax.swing.*;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.swing.FontIcon;
import org.kordamp.ikonli.swing.IkonResolver;

/** Reserve the icon's layout space while Ikonli registers its bundled fonts. */
final class DashboardIcon implements Icon {
    private static boolean ready;

    static {
        new SwingWorker<Void,Void>() {
            @Override protected Void doInBackground() {
                IkonResolver.getInstance();
                return null;
            }
            @Override protected void done() {
                try {
                    get();
                    ready = true;
                    for (Window window : Window.getWindows()) if (window.isShowing()) window.repaint();
                } catch (Exception unavailable) {
                    System.err.println("Dashboard icons unavailable.");
                }
            }
        }.execute();
    }

    private final Ikon code;
    private final int size;
    private Color color;
    private FontIcon icon;

    DashboardIcon(Ikon code, int size, Color color) {
        this.code = code;
        this.size = size;
        this.color = color;
    }

    void setIconColor(Color color) {
        this.color = color;
        if (icon != null) icon.setIconColor(color);
    }

    @Override public int getIconWidth() { return size; }
    @Override public int getIconHeight() { return size; }
    @Override public void paintIcon(Component c, Graphics g, int x, int y) {
        if (!ready) return;
        if (icon == null) icon = FontIcon.of(code,size,color);
        icon.paintIcon(c,g,x,y);
    }
}
