package com.example.project_final_cinema.ui.admin;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import org.junit.Test;

public final class AdminHierarchyFilterTest {
    @Test public void roomIsFilteredByCinemaId() {
        JsonObject room = item("cinema_id", "cinema-a", "room_id", "room-a");
        assertTrue(AdminEntityAdapter.matchesHierarchy("rooms", room, "cinema-a", ""));
        assertFalse(AdminEntityAdapter.matchesHierarchy("rooms", room, "cinema-b", ""));
    }

    @Test public void seatIsFilteredByCinemaThenRoom() {
        JsonObject seat = item("cinema_name", "CineApp Cầu Giấy", "room_id", "room-a");
        assertTrue(AdminEntityAdapter.matchesHierarchy("seats", seat, "CineApp Cầu Giấy", "room-a"));
        assertFalse(AdminEntityAdapter.matchesHierarchy("seats", seat, "CineApp Cầu Giấy", "room-b"));
        assertFalse(AdminEntityAdapter.matchesHierarchy("seats", seat, "CineApp Thủ Đức", "room-a"));
    }

    private static JsonObject item(String key1,String value1,String key2,String value2) {
        JsonObject item=new JsonObject();item.addProperty(key1,value1);item.addProperty(key2,value2);return item;
    }
}
