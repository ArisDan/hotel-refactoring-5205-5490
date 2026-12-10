package gr.uoi.cse.hotel.dto;

public class CancellationRequest {

    private String reason;
    private boolean waiveFee = false;
    private boolean refund = true;
    private boolean notifyGuest = true;

    public CancellationRequest() {
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public boolean isWaiveFee() {
        return waiveFee;
    }

    public void setWaiveFee(boolean waiveFee) {
        this.waiveFee = waiveFee;
    }

    public boolean isRefund() {
        return refund;
    }

    public void setRefund(boolean refund) {
        this.refund = refund;
    }

    public boolean isNotifyGuest() {
        return notifyGuest;
    }

    public void setNotifyGuest(boolean notifyGuest) {
        this.notifyGuest = notifyGuest;
    }
}