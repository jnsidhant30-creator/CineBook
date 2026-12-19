package com.movieticket.service;

import com.movieticket.dao.ScreenDAO;
import com.movieticket.dao.SeatDAO;
import com.movieticket.model.Screen;
import com.movieticket.model.Seat;
import java.util.List;

public class ScreenService {
    private final ScreenDAO screenDAO;
    private final SeatDAO seatDAO;

    public ScreenService() {
        this.screenDAO = new ScreenDAO();
        this.seatDAO = new SeatDAO();
    }

    public ScreenService(ScreenDAO screenDAO, SeatDAO seatDAO) {
        this.screenDAO = screenDAO;
        this.seatDAO = seatDAO;
    }

    public List<Screen> getAllScreens() {
        return screenDAO.getAllScreens();
    }

    public List<Screen> getScreensByTheatre(int theatreId) {
        return screenDAO.getScreensByTheatre(theatreId);
    }
    
    public List<Screen> getActiveScreensByTheatre(int theatreId) {
        return screenDAO.getActiveScreensByTheatre(theatreId);
    }

    public int addScreen(Screen screen) throws Exception {
        if (screen.getScreenName() == null || screen.getScreenName().trim().isEmpty()) {
            throw new Exception("Screen name is required.");
        }
        if (screen.getCapacity() <= 0) {
            throw new Exception("Capacity must be positive.");
        }
        
        int id = screenDAO.addScreen(screen);
        if (id <= 0) {
            throw new Exception("Failed to add screen.");
        }
        
        // Auto-generate seats for this new screen
        generateSeatsForScreen(screen.getTheatreId(), id, screen.getCapacity());
        
        return id;
    }

    public void updateScreen(Screen screen) throws Exception {
        if (screen.getScreenId() <= 0) {
            throw new Exception("Invalid screen ID.");
        }
        if (screen.getCapacity() <= 0) {
            throw new Exception("Capacity must be positive.");
        }
        // In a real production system, if capacity changes we would need a safe workflow
        // to handle existing bookings. For now, we update it.
        if (!screenDAO.updateScreen(screen)) {
            throw new Exception("Failed to update screen.");
        }
    }

    public void deleteScreen(int screenId) throws Exception {
        if (screenDAO.hasAssociatedShows(screenId)) {
            throw new Exception("Cannot delete — this screen has associated shows. Consider setting its status to INACTIVE instead.");
        }
        if (!screenDAO.deleteScreen(screenId)) {
            throw new Exception("Failed to delete screen.");
        }
    }
    
    private void generateSeatsForScreen(int theatreId, int screenId, int capacity) {
        int seatsPerRow = 10;
        int totalRows = (int) Math.ceil((double) capacity / seatsPerRow);
        for (int r = 0; r < totalRows; r++) {
            char rowChar = (char) ('A' + r);
            for (int s = 1; s <= seatsPerRow; s++) {
                int seatIndex = (r * seatsPerRow) + s;
                if (seatIndex > capacity) break;
                String seatNum = "" + rowChar + s;
                Seat seat = new Seat(0, theatreId, seatNum, "AVAILABLE");
                seat.setScreenId(screenId);
                seatDAO.addSeat(seat);
            }
        }
    }
}
