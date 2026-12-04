package com.example.project_final_cinema.model.auth;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import org.junit.Test;

public class AuthResponseTest {
    private final Gson gson = new Gson();

    @Test
    public void recognizesAnExplicitlyEmptyIdentitiesArray() {
        assertTrue(read("{\"id\":\"user-id\",\"identities\":[]}").hasEmptyIdentities());
        assertTrue(read("{\"user\":{\"id\":\"user-id\",\"identities\":[]}}").hasEmptyIdentities());
    }

    @Test
    public void missingOrPopulatedIdentitiesDoNotIndicateADuplicate() {
        assertFalse(read("{\"id\":\"user-id\"}").hasEmptyIdentities());
        assertFalse(read("{\"id\":\"user-id\",\"identities\":[{\"provider\":\"email\"}]}").hasEmptyIdentities());
    }

    private AuthResponse read(String json) {
        return gson.fromJson(json, AuthResponse.class);
    }
}
