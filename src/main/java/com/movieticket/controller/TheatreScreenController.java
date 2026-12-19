package com.movieticket.controller;

import com.movieticket.service.ScreenService;
import com.movieticket.service.TheatreService;
import com.movieticket.model.Screen;
import com.movieticket.model.Theatre;
import com.movieticket.util.ThemeManager;
import com.movieticket.view.TheatreScreenManagementView;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Optional;

/**
 * Controller for TheatreScreenManagementView.
 * Handles CRUD for both Theatres and Screens.
 * Refactored for Feature 6: Uses Services and SwingWorker for async execution.
 */
public class TheatreScreenController {

    private final TheatreService theatreService;
    private final ScreenService screenService;
    private TheatreScreenManagementView view;
    private Runnable onDataChanged;
    
    // In-memory cache for fast lookup
    private List<Theatre> cachedTheatres;

    public TheatreScreenController(TheatreService theatreService, ScreenService screenService) {
        this.theatreService = theatreService;
        this.screenService = screenService;
    }

    public void setOnDataChanged(Runnable onDataChanged) {
        this.onDataChanged = onDataChanged;
    }

    public void bindView(TheatreScreenManagementView view) {
        this.view = view;

        // Init Theatre tab
        refreshTheatresTable();
        clearTheatreForm();
        bindTheatreEvents();

        // Init Screens tab
        loadScreenTheatreCombo();
        refreshScreensTable();
        clearScreenForm();
        bindScreenEvents();
    }

    // ─── Theatre Tab ─────────────────────────────────────────────────────────

    private void bindTheatreEvents() {
        view.getAddTheatreBtn().addActionListener(e -> addTheatre());
        view.getUpdateTheatreBtn().addActionListener(e -> updateTheatre());
        view.getDeleteTheatreBtn().addActionListener(e -> deleteTheatre());
        view.getClearTheatreBtn().addActionListener(e -> clearTheatreForm());
        view.getTheatreSearchBtn().addActionListener(e -> searchTheatres());
        view.getTheatreRefreshBtn().addActionListener(e -> { clearTheatreForm(); refreshTheatresTable(); });

        view.getTheatresTable().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = view.getTheatresTable().getSelectedRow();
                if (row >= 0) populateTheatreForm(row);
            }
        });
    }

    private void addTheatre() {
        Theatre t = buildTheatreFromForm();
        if (t == null) return;
        
        view.getAddTheatreBtn().setEnabled(false);
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return theatreService.addTheatre(t);
            }
            @Override
            protected void done() {
                try {
                    int id = get();
                    ThemeManager.showInfo(view, "Theatre added successfully! (ID: " + id + ")", "Success");
                    clearTheatreForm();
                    refreshTheatresTable();
                    loadScreenTheatreCombo();
                    if (onDataChanged != null) onDataChanged.run();
                } catch (Exception ex) {
                    ThemeManager.showError(view, "Failed to add theatre: " + ex.getMessage(), "Error");
                } finally {
                    view.getAddTheatreBtn().setEnabled(true);
                }
            }
        }.execute();
    }

    private void updateTheatre() {
        String idStr = view.getTheatreIdField().getText().trim();
        if (idStr.isEmpty()) {
            ThemeManager.showWarning(view, "Please select a theatre from the table to update.", "No Selection");
            return;
        }
        Theatre t = buildTheatreFromForm();
        if (t == null) return;
        t.setTheatreId(Integer.parseInt(idStr));
        
        view.getUpdateTheatreBtn().setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                theatreService.updateTheatre(t);
                return null;
            }
            @Override
            protected void done() {
                try {
                    get();
                    ThemeManager.showInfo(view, "Theatre updated successfully.", "Success");
                    clearTheatreForm();
                    refreshTheatresTable();
                    loadScreenTheatreCombo();
                    if (onDataChanged != null) onDataChanged.run();
                } catch (Exception ex) {
                    ThemeManager.showError(view, "Failed to update theatre: " + ex.getMessage(), "Error");
                } finally {
                    view.getUpdateTheatreBtn().setEnabled(true);
                }
            }
        }.execute();
    }

    private void deleteTheatre() {
        String idStr = view.getTheatreIdField().getText().trim();
        if (idStr.isEmpty()) {
            ThemeManager.showWarning(view, "Please select a theatre to delete.", "No Selection");
            return;
        }
        int id = Integer.parseInt(idStr);
        
        int confirm = JOptionPane.showConfirmDialog(view,
                "Delete Theatre #" + id + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (confirm == JOptionPane.YES_OPTION) {
            view.getDeleteTheatreBtn().setEnabled(false);
            new SwingWorker<Void, Void>() {
                @Override
                protected Void doInBackground() throws Exception {
                    theatreService.deleteTheatre(id);
                    return null;
                }
                @Override
                protected void done() {
                    try {
                        get();
                        ThemeManager.showInfo(view, "Theatre deleted.", "Deleted");
                        clearTheatreForm();
                        refreshTheatresTable();
                        loadScreenTheatreCombo();
                        if (onDataChanged != null) onDataChanged.run();
                    } catch (Exception ex) {
                        ThemeManager.showError(view, "Failed to delete theatre: " + ex.getMessage(), "Error");
                    } finally {
                        view.getDeleteTheatreBtn().setEnabled(true);
                    }
                }
            }.execute();
        }
    }

    private Theatre buildTheatreFromForm() {
        String name = view.getTheatreNameField().getText().trim();
        String location = view.getTheatreLocationField().getText().trim();
        String city = view.getTheatreCityField().getText().trim();
        String contact = view.getTheatreContactField().getText().trim();
        String capacityStr = view.getTheatreCapacityField().getText().trim();
        String status = (String) view.getTheatreStatusCombo().getSelectedItem();

        if (name.isEmpty()) { ThemeManager.showWarning(view, "Theatre Name is required.", "Validation"); return null; }
        if (location.isEmpty()) { ThemeManager.showWarning(view, "Location is required.", "Validation"); return null; }
        if (city.isEmpty()) { ThemeManager.showWarning(view, "City is required.", "Validation"); return null; }

        int capacity = 100;
        try {
            if (!capacityStr.isEmpty()) capacity = Integer.parseInt(capacityStr);
            if (capacity <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            ThemeManager.showWarning(view, "Total Seats must be a positive number.", "Validation");
            return null;
        }

        Theatre t = new Theatre();
        t.setTheatreName(name);
        t.setLocation(location);
        t.setCity(city);
        t.setContactNumber(contact.isEmpty() ? null : contact);
        t.setTotalSeats(capacity);
        t.setStatus(status);
        return t;
    }

    private void populateTheatreForm(int row) {
        DefaultTableModel m = view.getTheatresTableModel();
        view.getTheatreIdField().setText(m.getValueAt(row, 0).toString());
        view.getTheatreNameField().setText(m.getValueAt(row, 1).toString());
        view.getTheatreLocationField().setText(m.getValueAt(row, 2).toString());
        view.getTheatreCityField().setText(m.getValueAt(row, 3).toString());
        Object contact = m.getValueAt(row, 4);
        view.getTheatreContactField().setText(contact != null ? contact.toString() : "");
        view.getTheatreCapacityField().setText(m.getValueAt(row, 5).toString());
        Object status = m.getValueAt(row, 7);
        if (status != null) view.getTheatreStatusCombo().setSelectedItem(status.toString());
    }

    private void clearTheatreForm() {
        view.getTheatreIdField().setText("");
        view.getTheatreNameField().setText("");
        view.getTheatreLocationField().setText("");
        view.getTheatreCityField().setText("");
        view.getTheatreContactField().setText("");
        view.getTheatreCapacityField().setText("");
        view.getTheatreStatusCombo().setSelectedIndex(0);
        view.getTheatreSearchField().setText("");
    }

    public void refreshTheatresTable() {
        new SwingWorker<List<Theatre>, Void>() {
            @Override
            protected List<Theatre> doInBackground() throws Exception {
                cachedTheatres = theatreService.getAllTheatres();
                return cachedTheatres;
            }
            @Override
            protected void done() {
                try {
                    List<Theatre> theatres = get();
                    DefaultTableModel m = view.getTheatresTableModel();
                    m.setRowCount(0);
                    for (Theatre t : theatres) {
                        m.addRow(new Object[]{
                            t.getTheatreId(),
                            t.getTheatreName(),
                            t.getLocation(),
                            t.getCity() != null ? t.getCity() : "",
                            t.getContactNumber() != null ? t.getContactNumber() : "",
                            t.getTotalSeats(),
                            t.getNumScreens(),
                            t.getStatus() != null ? t.getStatus() : "ACTIVE"
                        });
                    }
                } catch (Exception ex) {
                    ThemeManager.showError(view, "Failed to load theatres.", "Error");
                }
            }
        }.execute();
    }

    private void searchTheatres() {
        String keyword = view.getTheatreSearchField().getText().trim();
        new SwingWorker<List<Theatre>, Void>() {
            @Override
            protected List<Theatre> doInBackground() throws Exception {
                return theatreService.searchTheatres(keyword);
            }
            @Override
            protected void done() {
                try {
                    List<Theatre> theatres = get();
                    DefaultTableModel m = view.getTheatresTableModel();
                    m.setRowCount(0);
                    for (Theatre t : theatres) {
                        m.addRow(new Object[]{
                            t.getTheatreId(), t.getTheatreName(), t.getLocation(),
                            t.getCity() != null ? t.getCity() : "",
                            t.getContactNumber() != null ? t.getContactNumber() : "",
                            t.getTotalSeats(), t.getNumScreens(),
                            t.getStatus() != null ? t.getStatus() : "ACTIVE"
                        });
                    }
                } catch (Exception ex) {
                    ThemeManager.showError(view, "Failed to search theatres.", "Error");
                }
            }
        }.execute();
    }

    // ─── Screen Tab ──────────────────────────────────────────────────────────

    private void bindScreenEvents() {
        view.getAddScreenBtn().addActionListener(e -> addScreen());
        view.getUpdateScreenBtn().addActionListener(e -> updateScreen());
        view.getDeleteScreenBtn().addActionListener(e -> deleteScreen());
        view.getClearScreenBtn().addActionListener(e -> clearScreenForm());
        view.getScreenRefreshBtn().addActionListener(e -> { clearScreenForm(); refreshScreensTable(); });

        view.getScreensTable().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = view.getScreensTable().getSelectedRow();
                if (row >= 0) populateScreenForm(row);
            }
        });
    }

    private void loadScreenTheatreCombo() {
        new SwingWorker<List<Theatre>, Void>() {
            @Override
            protected List<Theatre> doInBackground() throws Exception {
                return theatreService.getAllTheatres();
            }
            @Override
            protected void done() {
                try {
                    List<Theatre> theatres = get();
                    JComboBox<String> combo = view.getScreenTheatreCombo();
                    combo.removeAllItems();
                    combo.addItem("— Select Theatre —");
                    for (Theatre t : theatres) {
                        combo.addItem(t.getTheatreId() + " - " + t.getTheatreName());
                    }
                } catch (Exception ignored) {}
            }
        }.execute();
    }

    private void addScreen() {
        Screen s = buildScreenFromForm();
        if (s == null) return;
        
        view.getAddScreenBtn().setEnabled(false);
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return screenService.addScreen(s);
            }
            @Override
            protected void done() {
                try {
                    int id = get();
                    ThemeManager.showInfo(view, "Screen and initial seats generated successfully! (ID: " + id + ")", "Success");
                    clearScreenForm();
                    refreshScreensTable();
                    if (onDataChanged != null) onDataChanged.run();
                } catch (Exception ex) {
                    ThemeManager.showError(view, "Failed to add screen: " + ex.getMessage(), "Error");
                } finally {
                    view.getAddScreenBtn().setEnabled(true);
                }
            }
        }.execute();
    }

    private void updateScreen() {
        String idStr = view.getScreenIdField().getText().trim();
        if (idStr.isEmpty()) {
            ThemeManager.showWarning(view, "Please select a screen from the table to update.", "No Selection");
            return;
        }
        Screen s = buildScreenFromForm();
        if (s == null) return;
        s.setScreenId(Integer.parseInt(idStr));
        
        view.getUpdateScreenBtn().setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                screenService.updateScreen(s);
                return null;
            }
            @Override
            protected void done() {
                try {
                    get();
                    ThemeManager.showInfo(view, "Screen updated successfully.", "Success");
                    clearScreenForm();
                    refreshScreensTable();
                    if (onDataChanged != null) onDataChanged.run();
                } catch (Exception ex) {
                    ThemeManager.showError(view, "Failed to update screen: " + ex.getMessage(), "Error");
                } finally {
                    view.getUpdateScreenBtn().setEnabled(true);
                }
            }
        }.execute();
    }

    private void deleteScreen() {
        String idStr = view.getScreenIdField().getText().trim();
        if (idStr.isEmpty()) {
            ThemeManager.showWarning(view, "Please select a screen to delete.", "No Selection");
            return;
        }
        int id = Integer.parseInt(idStr);
        
        int confirm = JOptionPane.showConfirmDialog(view,
                "Delete Screen #" + id + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (confirm == JOptionPane.YES_OPTION) {
            view.getDeleteScreenBtn().setEnabled(false);
            new SwingWorker<Void, Void>() {
                @Override
                protected Void doInBackground() throws Exception {
                    screenService.deleteScreen(id);
                    return null;
                }
                @Override
                protected void done() {
                    try {
                        get();
                        ThemeManager.showInfo(view, "Screen deleted.", "Deleted");
                        clearScreenForm();
                        refreshScreensTable();
                        if (onDataChanged != null) onDataChanged.run();
                    } catch (Exception ex) {
                        ThemeManager.showError(view, "Failed to delete screen: " + ex.getMessage(), "Error");
                    } finally {
                        view.getDeleteScreenBtn().setEnabled(true);
                    }
                }
            }.execute();
        }
    }

    private Screen buildScreenFromForm() {
        String theatreStr = (String) view.getScreenTheatreCombo().getSelectedItem();
        if (theatreStr == null || theatreStr.startsWith("—")) {
            ThemeManager.showWarning(view, "Please select a theatre for this screen.", "Validation");
            return null;
        }
        int theatreId = Integer.parseInt(theatreStr.split(" - ")[0].trim());

        String name = view.getScreenNameField().getText().trim();
        if (name.isEmpty()) { ThemeManager.showWarning(view, "Screen Name is required.", "Validation"); return null; }

        String type = (String) view.getScreenTypeCombo().getSelectedItem();
        String capStr = view.getScreenCapacityField().getText().trim();
        String status = (String) view.getScreenStatusCombo().getSelectedItem();

        int capacity = 100;
        try {
            if (!capStr.isEmpty()) capacity = Integer.parseInt(capStr);
            if (capacity <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            ThemeManager.showWarning(view, "Capacity must be a positive number.", "Validation");
            return null;
        }

        return new Screen(0, theatreId, name, type, capacity, status);
    }

    private void populateScreenForm(int row) {
        DefaultTableModel m = view.getScreensTableModel();
        view.getScreenIdField().setText(m.getValueAt(row, 0).toString());
        view.getScreenNameField().setText(m.getValueAt(row, 2).toString());
        view.getScreenTypeCombo().setSelectedItem(m.getValueAt(row, 3).toString());
        view.getScreenCapacityField().setText(m.getValueAt(row, 4).toString());
        Object status = m.getValueAt(row, 5);
        if (status != null) view.getScreenStatusCombo().setSelectedItem(status.toString());
        
        String theatreName = m.getValueAt(row, 1).toString();
        for (int i = 0; i < view.getScreenTheatreCombo().getItemCount(); i++) {
            String item = view.getScreenTheatreCombo().getItemAt(i);
            if (item != null && item.contains(theatreName)) {
                view.getScreenTheatreCombo().setSelectedIndex(i);
                break;
            }
        }
    }

    private void clearScreenForm() {
        view.getScreenIdField().setText("");
        view.getScreenNameField().setText("");
        view.getScreenCapacityField().setText("");
        if (view.getScreenTheatreCombo().getItemCount() > 0) view.getScreenTheatreCombo().setSelectedIndex(0);
        view.getScreenTypeCombo().setSelectedIndex(0);
        view.getScreenStatusCombo().setSelectedIndex(0);
    }

    public void refreshScreensTable() {
        new SwingWorker<List<Screen>, Void>() {
            @Override
            protected List<Screen> doInBackground() throws Exception {
                if (cachedTheatres == null) {
                    cachedTheatres = theatreService.getAllTheatres();
                }
                return screenService.getAllScreens();
            }
            @Override
            protected void done() {
                try {
                    List<Screen> screens = get();
                    DefaultTableModel m = view.getScreensTableModel();
                    m.setRowCount(0);
                    for (Screen sc : screens) {
                        String theatreName = "Theatre #" + sc.getTheatreId();
                        if (cachedTheatres != null) {
                            for (Theatre t : cachedTheatres) {
                                if (t.getTheatreId() == sc.getTheatreId()) {
                                    theatreName = t.getTheatreName();
                                    break;
                                }
                            }
                        }
                        m.addRow(new Object[]{
                            sc.getScreenId(),
                            theatreName,
                            sc.getScreenName(),
                            sc.getScreenType(),
                            sc.getCapacity(),
                            sc.getStatus()
                        });
                    }
                } catch (Exception ex) {
                    ThemeManager.showError(view, "Failed to load screens.", "Error");
                }
            }
        }.execute();
    }
}
