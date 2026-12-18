package com.kakum.lodge.model;

import com.kakum.lodge.pricing.PriceQuote;

import java.time.LocalDate;

public class Booking {

    private final Long id;
    private final Long cabinId;
    private final LocalDate checkIn;
    private final LocalDate checkOut;
    private final int guests;
    private final String guestName;
    private final String phone;
    private final PriceQuote price; // null when the booking was never priced

    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
                   int guests, String guestName, String phone) {
        this(id, cabinId, checkIn, checkOut, guests, guestName, phone, null);
    }

    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
                   int guests, String guestName, String phone, PriceQuote price) {
        this.id = id;
        this.cabinId = cabinId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.guests = guests;
        this.guestName = guestName;
        this.phone = phone;
        this.price = price;
    }

    /** Check-out day is free, so a stay ending on the 23rd does not clash with one starting on the 23rd. */
    public boolean overlaps(LocalDate otherCheckIn, LocalDate otherCheckOut) {
        return checkIn.isBefore(otherCheckOut) && otherCheckIn.isBefore(checkOut);
    }

    public Long getId() { return id; }
    public Long getCabinId() { return cabinId; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public int getGuests() { return guests; }
    public String getGuestName() { return guestName; }
    public String getPhone() { return phone; }
    public PriceQuote getPrice() { return price; }
}
