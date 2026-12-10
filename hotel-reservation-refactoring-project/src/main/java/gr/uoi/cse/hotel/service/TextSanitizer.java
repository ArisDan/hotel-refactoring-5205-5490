package gr.uoi.cse.hotel.service;

/** Shared implementation of the original HotelManager.clean(String). */
final class TextSanitizer {
    private TextSanitizer() {}

    static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
