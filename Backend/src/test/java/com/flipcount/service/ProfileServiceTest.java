package com.flipcount.service;

import com.flipcount.dto.ProfileRequest;
import com.flipcount.entity.Profile;
import com.flipcount.entity.User;
import com.flipcount.repository.ProfileRepository;
import com.flipcount.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock private ProfileRepository profiles;
    @Mock private UserRepository users;
    @InjectMocks private ProfileService profileService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setEmail("u@u.com");
    }

    @Test
    void create_SavesProfile() {
        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(profiles.findByUserId(1L)).thenReturn(Collections.emptyList());
        when(profiles.save(any(Profile.class))).thenAnswer(inv -> {
            Profile p = inv.getArgument(0);
            p.setId(10L);
            return p;
        });

        ProfileRequest req = new ProfileRequest();
        req.setName("Мой профиль");

        Profile result = profileService.create("u@u.com", req);

        assertNotNull(result);
        assertEquals("Мой профиль", result.getName());
        assertTrue(result.getActive());
    }

    @Test
    void activate_DeactivatesOthers() {
        Profile p1 = new Profile(); p1.setId(1L); p1.setUser(user); p1.setActive(true);
        Profile p2 = new Profile(); p2.setId(2L); p2.setUser(user); p2.setActive(false);

        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(profiles.findByUserId(1L)).thenReturn(List.of(p1, p2));
        when(profiles.save(any(Profile.class))).thenAnswer(inv -> inv.getArgument(0));

        profileService.activate("u@u.com", 2L);

        assertFalse(p1.getActive());
        assertTrue(p2.getActive());
    }

    @Test
    void delete_NotOwner_ThrowsException() {
        User other = new User(); other.setEmail("other@test.com");
        Profile p = new Profile(); p.setId(1L); p.setUser(other);
        when(profiles.findById(1L)).thenReturn(Optional.of(p));

        assertThrows(IllegalArgumentException.class,
                () -> profileService.delete("u@u.com", 1L));
    }
}