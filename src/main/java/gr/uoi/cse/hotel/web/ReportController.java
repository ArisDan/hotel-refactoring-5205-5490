package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.HotelManager;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ReportController {

    private final HotelManager manager;

    public ReportController(HotelManager manager) {
        this.manager = manager;
    }

    // Display reports page
    @GetMapping("/reports")
    public String reports() {
        return "reports";
    }

    // Export management report
    @GetMapping("/reports/export")
    public ResponseEntity<String> report(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,

            @RequestParam(defaultValue = "false")
            boolean includeCancelled,

            @RequestParam(defaultValue = "true")
            boolean details,

            @RequestParam(defaultValue = "TEXT")
            String format) {

        String data = manager.managementReport(
            from,
            to,
            includeCancelled,
            details,
            format
        );

        return ResponseEntity.ok()
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                "attachment;filename=hotel-report."
                + ("CSV".equalsIgnoreCase(format)
                    ? "csv"
                    : "txt")
            )
            .contentType(MediaType.TEXT_PLAIN)
            .body(data);
    }
}