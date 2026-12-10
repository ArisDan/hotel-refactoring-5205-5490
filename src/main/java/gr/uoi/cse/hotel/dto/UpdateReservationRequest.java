package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public class UpdateReservationRequest {

    private Long roomId;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate checkIn;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate checkOut;

    private int adults;
    private int children = 0;

    private boolean breakfast = false;
    private boolean parking = false;
    private boolean airportTransfer = false;

    private String specialRequests;
    private String source;
    private String promoCode;

    private boolean notifyGuest = true;

    public UpdateReservationRequest() {
    }

    public Long getRoomId() {
        return roomId;
    }

    public void setRoomId(Long roomId) {
        this.roomId = roomId;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public void setCheckIn(LocalDate checkIn) {
        this.checkIn = checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    public void setCheckOut(LocalDate checkOut) {
        this.checkOut = checkOut;
    }

    public int getAdults() {
        return adults;
    }

    public void setAdults(int adults) {
        this.adults = adults;
    }

    public int getChildren() {
        return children;
    }

    public void setChildren(int children) {
        this.children = children;
    }

    public boolean isBreakfast() {
        return breakfast;
    }

    public void setBreakfast(boolean breakfast) {
        this.breakfast = breakfast;
    }

    public boolean isParking() {
        return parking;
    }

    public void setParking(boolean parking) {
        this.parking = parking;
    }

    public boolean isAirportTransfer() {
        return airportTransfer;
    }

    public void setAirportTransfer(boolean airportTransfer) {
        this.airportTransfer = airportTransfer;
    }

    public String getSpecialRequests() {
        return specialRequests;
    }

    public void setSpecialRequests(String specialRequests) {
        this.specialRequests = specialRequests;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getPromoCode() {
        return promoCode;
    }

    public void setPromoCode(String promoCode) {
        this.promoCode = promoCode;
    }

    public boolean isNotifyGuest() {
        return notifyGuest;
    }

    public void setNotifyGuest(boolean notifyGuest) {
        this.notifyGuest = notifyGuest;
    }
}