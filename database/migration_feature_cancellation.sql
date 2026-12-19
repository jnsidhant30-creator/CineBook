-- ============================================
-- FEATURE 1: CANCELLATION & REFUNDS SCHEMA
-- ============================================

USE movie_ticket_management;

CREATE TABLE IF NOT EXISTS refunds (
    refund_id INT PRIMARY KEY AUTO_INCREMENT,
    booking_id INT NOT NULL,
    payment_id INT NULL,
    refund_reference VARCHAR(50) UNIQUE NOT NULL,
    refund_amount DECIMAL(10,2) NOT NULL,
    status VARCHAR(20) DEFAULT 'REFUND_PENDING',
    failure_reason VARCHAR(255),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    processed_at DATETIME NULL,
    FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE
);

CREATE INDEX idx_refunds_booking ON refunds(booking_id);
