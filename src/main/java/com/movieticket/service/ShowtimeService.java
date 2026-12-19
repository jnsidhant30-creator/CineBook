package com.movieticket.service;

import com.movieticket.dao.ShowDAO;
import com.movieticket.model.Show;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class ShowtimeService {
    private final ShowDAO showDAO;

    public ShowtimeService() {
        this.showDAO = new ShowDAO();
    }

    public ShowtimeService(ShowDAO showDAO) {
        this.showDAO = showDAO;
    }

    public List<Show> getAllShows() {
        return showDAO.getAllShows();
    }

    public List<Show> searchShows(String query) {
        return showDAO.searchShows(query);
    }
    
    public List<Show> getShowsByTheatreAndDate(int theatreId, LocalDate date) {
        return showDAO.getShowsByTheatreAndDate(theatreId, date);
    }

    public int addShow(Show show) throws Exception {
        validateShow(show);
        
        int id = showDAO.addShow(show);
        if (id <= 0) {
            throw new Exception("Failed to add showtime.");
        }
        return id;
    }

    public void updateShow(Show show) throws Exception {
        if (show.getShowId() <= 0) {
            throw new Exception("Invalid show ID.");
        }
        
        validateShow(show);
        
        if (!showDAO.updateShow(show)) {
            throw new Exception("Failed to update showtime.");
        }
    }

    public void cancelShow(int showId) throws Exception {
        if (showDAO.hasAssociatedBookings(showId)) {
            // Cannot hard delete, set status to CANCELLED
            Show show = showDAO.getShowById(showId).orElseThrow(() -> new Exception("Show not found."));
            show.setStatus("CANCELLED");
            if (!showDAO.updateShow(show)) {
                throw new Exception("Failed to cancel showtime.");
            }
        } else {
            if (!showDAO.deleteShow(showId)) {
                throw new Exception("Failed to delete showtime.");
            }
        }
    }

    private void validateShow(Show show) throws Exception {
        if (show.getMovieId() <= 0) throw new Exception("Invalid movie.");
        if (show.getTheatreId() <= 0) throw new Exception("Invalid theatre.");
        if (show.getScreenId() <= 0) throw new Exception("Invalid screen.");
        if (show.getShowDate() == null) throw new Exception("Show date is required.");
        if (show.getShowDate().isBefore(LocalDate.now())) throw new Exception("Show date cannot be in the past.");
        if (show.getShowTime() == null) throw new Exception("Start time is required.");
        if (show.getEndTime() == null) throw new Exception("End time is required.");
        if (!show.getEndTime().isAfter(show.getShowTime())) throw new Exception("End time must be after start time.");
        if (show.getTicketPrice() == null || show.getTicketPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new Exception("Ticket price must be positive.");
        }
    }
    
    /**
     * Detects overlapping scheduling conflicts for the same theatre, screen, and date.
     * Includes a 15-minute buffer time after existing shows.
     * Returns the conflicting Show if found, or null if no conflict.
     */
    public Show hasScheduleConflict(int theatreId, String screenNumber, LocalDate showDate, LocalTime newStart, LocalTime newEnd, int excludeShowId) {
        List<Show> existingShows = showDAO.getShowsByTheatreAndDate(theatreId, showDate);
        for (Show existing : existingShows) {
            if (excludeShowId > 0 && existing.getShowId() == excludeShowId) continue;
            if (!existing.getScreenNumber().equals(screenNumber)) continue;
            // Ignore cancelled shows in conflict detection
            if ("CANCELLED".equalsIgnoreCase(existing.getStatus())) continue;

            LocalTime exStart = existing.getShowTime();
            LocalTime exEnd = existing.getEndTime();
            if (exEnd == null) {
                // assume 120 mins if missing
                exEnd = exStart.plusMinutes(120);
            }
            
            // Add 15-minute buffer
            exEnd = exEnd.plusMinutes(15);

            // Overlap check: existingStart < newEnd && existingEnd > newStart
            if (exStart.isBefore(newEnd) && exEnd.isAfter(newStart)) {
                return existing;
            }
        }
        return null;
    }

    /**
     * Finds up to 3 available time slots for the given date, screen, and required duration.
     * Searches from 09:00 to 23:00.
     */
    public List<LocalTime> findAvailableSlots(int theatreId, String screenNumber, LocalDate showDate, int durationMinutes) {
        List<LocalTime> availableSlots = new ArrayList<>();
        List<Show> existingShows = showDAO.getShowsByTheatreAndDate(theatreId, showDate);
        
        // Filter and sort existing shows for this screen
        List<Show> screenShows = new ArrayList<>();
        for (Show s : existingShows) {
            if (s.getScreenNumber().equals(screenNumber) && !"CANCELLED".equalsIgnoreCase(s.getStatus())) {
                screenShows.add(s);
            }
        }
        screenShows.sort((s1, s2) -> s1.getShowTime().compareTo(s2.getShowTime()));

        LocalTime currentTime = LocalTime.of(9, 0); // Start scheduling at 9 AM
        LocalTime endOfDay = LocalTime.of(23, 0); // End scheduling at 11 PM

        while (currentTime.plusMinutes(durationMinutes).isBefore(endOfDay) && availableSlots.size() < 3) {
            LocalTime proposedStart = currentTime;
            LocalTime proposedEnd = proposedStart.plusMinutes(durationMinutes);
            
            boolean conflict = false;
            for (Show existing : screenShows) {
                LocalTime exStart = existing.getShowTime();
                LocalTime exEnd = existing.getEndTime() != null ? existing.getEndTime() : exStart.plusMinutes(120);
                exEnd = exEnd.plusMinutes(15); // 15 min buffer

                if (exStart.isBefore(proposedEnd) && exEnd.isAfter(proposedStart)) {
                    conflict = true;
                    currentTime = exEnd; // Jump to end of conflicting show + buffer
                    break;
                }
            }

            if (!conflict) {
                availableSlots.add(proposedStart);
                currentTime = proposedStart.plusMinutes(30); // Try next slot 30 mins later
            }
        }
        return availableSlots;
    }
}
