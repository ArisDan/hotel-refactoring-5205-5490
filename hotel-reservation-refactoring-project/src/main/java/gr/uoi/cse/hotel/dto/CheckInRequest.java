package gr.uoi.cse.hotel.dto;

public class CheckInRequest {

    private int actualAdults;
    private int actualChildren = 0;
    private String documentNumber;
    private boolean roomInspected = false;
    private String notes;
    private boolean sendWelcome = true;

    public CheckInRequest() {
    }

    public int getActualAdults() {
        return actualAdults;
    }

    public void setActualAdults(int actualAdults) {
        this.actualAdults = actualAdults;
    }

    public int getActualChildren() {
        return actualChildren;
    }

    public void setActualChildren(int actualChildren) {
        this.actualChildren = actualChildren;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public void setDocumentNumber(String documentNumber) {
        this.documentNumber = documentNumber;
    }

    public boolean isRoomInspected() {
        return roomInspected;
    }

    public void setRoomInspected(boolean roomInspected) {
        this.roomInspected = roomInspected;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public boolean isSendWelcome() {
        return sendWelcome;
    }

    public void setSendWelcome(boolean sendWelcome) {
        this.sendWelcome = sendWelcome;
    }
}