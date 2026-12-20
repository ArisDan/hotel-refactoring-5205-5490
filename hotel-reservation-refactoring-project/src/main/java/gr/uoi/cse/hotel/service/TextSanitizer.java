package gr.uoi.cse.hotel.service;

final class TextSanitizer {
    private TextSanitizer() {}

    static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
