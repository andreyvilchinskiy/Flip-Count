package com.flipcount.service;

import com.flipcount.dto.SupportRequest;
import com.flipcount.entity.SupportMessage;
import com.flipcount.entity.User;
import com.flipcount.repository.SupportRepository;
import com.flipcount.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupportServiceTest {

    @Mock private SupportRepository support;
    @Mock private UserRepository users;
    @InjectMocks private SupportService supportService;

    @Test
    void create_SavesMessage() {
        User user = new User();
        user.setEmail("u@u.com");
        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(support.save(any(SupportMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        SupportRequest req = new SupportRequest();
        req.setTopic("Баг");
        req.setMessage("Не работает");

        supportService.create("u@u.com", req);

        verify(support).save(any(SupportMessage.class));
    }
}