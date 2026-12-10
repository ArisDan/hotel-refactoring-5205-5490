package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.HotelManager;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class RoomController {

    private final HotelManager manager;

    public RoomController(HotelManager manager) {
        this.manager = manager;
    }

    @PostMapping("/rooms/{id}/clean")
    public String clean(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false")
                boolean inspected,
            @RequestParam(defaultValue = "housekeeping")
                String employee,
            RedirectAttributes f) {

        return ControllerActionExecutor.executeAction(
            () -> manager.markRoomClean(
                id,
                inspected,
                employee
            ),
            "Room marked clean",
            "/",
            f
        );
    }
}