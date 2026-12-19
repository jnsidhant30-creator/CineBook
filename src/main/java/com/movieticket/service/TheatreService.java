package com.movieticket.service;

import com.movieticket.dao.TheatreDAO;
import com.movieticket.model.Theatre;
import java.util.List;
import java.util.Optional;

public class TheatreService {
    private final TheatreDAO theatreDAO;

    public TheatreService() {
        this.theatreDAO = new TheatreDAO();
    }

    public TheatreService(TheatreDAO theatreDAO) {
        this.theatreDAO = theatreDAO;
    }

    public List<Theatre> getAllTheatres() {
        return theatreDAO.getAllTheatres();
    }
    
    public List<Theatre> getActiveTheatres() {
        return theatreDAO.getActiveTheatres();
    }
    
    public List<Theatre> searchTheatres(String keyword) {
        return theatreDAO.searchTheatres(keyword);
    }

    public int addTheatre(Theatre theatre) throws Exception {
        if (theatre.getTheatreName() == null || theatre.getTheatreName().trim().isEmpty()) {
            throw new Exception("Theatre name is required.");
        }
        if (theatre.getLocation() == null || theatre.getLocation().trim().isEmpty()) {
            throw new Exception("Theatre location is required.");
        }
        int id = theatreDAO.addTheatre(theatre);
        if (id <= 0) {
            throw new Exception("Failed to add theatre to the database.");
        }
        return id;
    }

    public void updateTheatre(Theatre theatre) throws Exception {
        if (theatre.getTheatreId() <= 0) {
            throw new Exception("Invalid theatre ID.");
        }
        if (theatre.getTheatreName() == null || theatre.getTheatreName().trim().isEmpty()) {
            throw new Exception("Theatre name is required.");
        }
        if (!theatreDAO.updateTheatre(theatre)) {
            throw new Exception("Failed to update theatre.");
        }
    }

    public void deleteTheatre(int theatreId) throws Exception {
        if (theatreDAO.hasAssociatedRecords(theatreId)) {
            throw new Exception("Cannot delete — this theatre has associated shows, seats, or bookings. Consider setting its status to INACTIVE instead.");
        }
        if (!theatreDAO.deleteTheatre(theatreId)) {
            throw new Exception("Failed to delete theatre.");
        }
    }
}
