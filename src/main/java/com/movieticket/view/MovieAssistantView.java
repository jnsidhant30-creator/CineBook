package com.movieticket.view;

import com.movieticket.util.CineBookTheme;
import com.movieticket.util.ThemeManager;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;
import java.awt.*;

public class MovieAssistantView extends JPanel {

    private final JEditorPane chatPane;
    private final StringBuilder chatHtml;
    private final JTextField inputField;
    private final JButton askButton;
    private final JButton clearButton;
    private final JLabel loadingIndicator;
    private com.movieticket.view.components.ResponsiveGridPanel moviesGridPanel;

    public MovieAssistantView() {
        setLayout(new BorderLayout());
        setOpaque(false);
        setBorder(new EmptyBorder(30, 40, 30, 40));

        // Header
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(false);
        
        JLabel titleLabel = new JLabel("CineBook AI Assistant");
        titleLabel.setFont(ThemeManager.getFont(Font.BOLD, 26));
        titleLabel.setForeground(CineBookTheme.TEXT_PRIMARY);

        JLabel subtitleLabel = new JLabel("Ask about movie recommendations from our catalog.");
        subtitleLabel.setFont(ThemeManager.getSmallFont());
        subtitleLabel.setForeground(CineBookTheme.TEXT_MUTED);

        JPanel titleBox = new JPanel();
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));
        titleBox.setOpaque(false);
        titleBox.add(titleLabel);
        titleBox.add(subtitleLabel);

        headerPanel.add(titleBox, BorderLayout.WEST);

        clearButton = new JButton("Clear Chat");
        ThemeManager.styleSecondaryButton(clearButton);
        headerPanel.add(clearButton, BorderLayout.EAST);

        add(headerPanel, BorderLayout.NORTH);

        // Chat Area
        chatPane = new JEditorPane();
        chatPane.setEditable(false);
        chatPane.setContentType("text/html");
        chatPane.setOpaque(true);
        chatPane.setBackground(CineBookTheme.BG_CARD);

        HTMLEditorKit kit = new HTMLEditorKit();
        StyleSheet styleSheet = kit.getStyleSheet();
        
        // Match CineBookTheme colors
        String css = "body { font-family: sans-serif; font-size: 13px; color: #E0E0E0; margin: 15px; background-color: #1E1E1E; } " +
                     "a { color: #64B5F6; text-decoration: none; font-weight: bold; } " +
                     "a:hover { text-decoration: underline; } " +
                     "b, strong { color: #FFFFFF; }";
        styleSheet.addRule(css);
        chatPane.setEditorKit(kit);
        
        chatHtml = new StringBuilder();

        appendMessage("AI", "Hello! I am your CineBook AI Assistant. What kind of movie are you looking for?");

        JScrollPane scrollPane = new JScrollPane(chatPane);
        scrollPane.setBorder(BorderFactory.createLineBorder(CineBookTheme.BORDER_COLOR));
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.setPreferredSize(new Dimension(100, 200));
        
        // Movie grid for AI Concierge
        moviesGridPanel = new com.movieticket.view.components.ResponsiveGridPanel();
        
        JPanel centerPanel = new JPanel(new BorderLayout());
        centerPanel.setOpaque(false);
        centerPanel.setBorder(new EmptyBorder(20, 0, 20, 0));
        centerPanel.add(scrollPane, BorderLayout.NORTH);
        
        JScrollPane gridScrollPane = new JScrollPane(moviesGridPanel);
        gridScrollPane.setOpaque(false);
        gridScrollPane.getViewport().setOpaque(false);
        gridScrollPane.setBorder(null);
        gridScrollPane.getVerticalScrollBar().setUnitIncrement(16);
        centerPanel.add(gridScrollPane, BorderLayout.CENTER);
        
        add(centerPanel, BorderLayout.CENTER);

        // Input Area
        JPanel inputPanel = new JPanel(new BorderLayout(10, 0));
        inputPanel.setOpaque(false);

        inputField = new JTextField();
        ThemeManager.styleTextField(inputField);
        inputField.setPreferredSize(new Dimension(0, 45));
        inputField.putClientProperty("JTextField.placeholderText", "Ask for a recommendation (e.g. 'I want a sci-fi movie')...");
        
        askButton = new JButton("Ask");
        ThemeManager.stylePrimaryButton(askButton);
        askButton.setPreferredSize(new Dimension(100, 45));

        loadingIndicator = new JLabel(" Thinking...");
        loadingIndicator.setForeground(CineBookTheme.TEXT_MUTED);
        loadingIndicator.setFont(ThemeManager.getLabelFont());
        loadingIndicator.setVisible(false);

        JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actionPanel.setOpaque(false);
        actionPanel.add(loadingIndicator);
        actionPanel.add(askButton);

        inputPanel.add(inputField, BorderLayout.CENTER);
        inputPanel.add(actionPanel, BorderLayout.EAST);

        add(inputPanel, BorderLayout.SOUTH);
    }

    public void appendMessage(String sender, String message) {
        // Basic Markdown parsing for links: [Title](movie:ID) -> <a href="movie:ID">Title</a>
        // And bold: **text** -> <b>text</b>
        String htmlMessage = message
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\n", "<br>");
                
        // Convert Markdown links back to HTML (safely, since we just escaped HTML tags above)
        // using simple regex replacement
        htmlMessage = htmlMessage.replaceAll("\\[(.*?)\\]\\((movie:[^)]+)\\)", "<a href=\"$2\">$1</a>");
        htmlMessage = htmlMessage.replaceAll("\\*\\*(.*?)\\*\\*", "<b>$1</b>");

        String formatted = "<b>" + sender + ":</b> " + htmlMessage + "<br><br>";
        chatHtml.append(formatted);
        chatPane.setText("<html><body>" + chatHtml.toString() + "</body></html>");
        
        // Scroll to bottom
        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = ((JScrollPane) chatPane.getParent().getParent()).getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });
    }

    public void clearChat() {
        chatHtml.setLength(0);
        chatPane.setText("");
        appendMessage("AI", "Hello! I am your CineBook AI Assistant. What kind of movie are you looking for?");
    }

    public void setLoading(boolean loading) {
        loadingIndicator.setVisible(loading);
        askButton.setEnabled(!loading);
        inputField.setEnabled(!loading);
    }

    public String getInputValue() {
        return inputField.getText().trim();
    }

    public void clearInput() {
        inputField.setText("");
    }

    public com.movieticket.view.components.ResponsiveGridPanel getMoviesGridPanel() {
        return moviesGridPanel;
    }

    public JButton getAskButton() {
        return askButton;
    }

    public JButton getClearButton() {
        return clearButton;
    }
    
    public JTextField getInputField() {
        return inputField;
    }
    
    public JEditorPane getChatPane() {
        return chatPane;
    }
}
