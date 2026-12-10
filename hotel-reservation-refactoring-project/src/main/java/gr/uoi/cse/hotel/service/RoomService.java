package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class RoomService {

    private final RoomRepository rooms;
    private final AuditService audit;

    public RoomService(RoomRepository rooms, AuditService audit) {
            this.rooms = rooms;
            this.audit = audit;
        }

    public void markRoomClean(Long id, boolean inspected, String employee) {
    	Room r = rooms.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
    	if (!inspected)
    		throw new IllegalArgumentException("Room inspection is required");
    	r.setClean(true);
    	rooms.save(r);
    	audit.recordEvent(
    		    "ROOM",
    		    id,
    		    "CLEANED",
    		    employee,
    		    "room=" + r.getNumber(),
    		    LocalDateTime.now()
    		);

    }

    public List<Room> allRooms() {
    	return rooms.findAll();

    }

    public List<Room> activeRooms() {
    	return rooms.findByActiveTrueOrderByNumber();

    }

}
