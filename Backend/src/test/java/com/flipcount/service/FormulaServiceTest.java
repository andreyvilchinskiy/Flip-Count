package com.flipcount.service;

import com.flipcount.dto.FormulaFieldDto;
import com.flipcount.dto.FormulaRequest;
import com.flipcount.entity.Formula;
import com.flipcount.entity.User;
import com.flipcount.repository.FormulaRepository;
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
class FormulaServiceTest {

    @Mock private FormulaRepository formulas;
    @Mock private UserRepository users;
    @InjectMocks private FormulaService formulaService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setEmail("u@u.com");
    }

    @Test
    void create_WithFields_SavesFormula() {
        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(formulas.findByUserIdOrderByCreatedAtAsc(1L)).thenReturn(Collections.emptyList());
        when(formulas.save(any(Formula.class))).thenAnswer(inv -> {
            Formula f = inv.getArgument(0);
            if (f.getId() == null) f.setId(10L);
            return f;
        });

        FormulaRequest req = new FormulaRequest();
        req.setName("Тест");
        req.setExpression("B - A");

        FormulaFieldDto f1 = new FormulaFieldDto();
        f1.setLabel("Покупка");
        f1.setVariable("A");
        FormulaFieldDto f2 = new FormulaFieldDto();
        f2.setLabel("Продажа");
        f2.setVariable("B");
        req.setFields(List.of(f1, f2));

        Formula result = formulaService.create("u@u.com", req);

        assertNotNull(result);
        assertEquals("Тест", result.getName());
        assertEquals("B - A", result.getExpression());
        assertEquals(2, result.getFields().size());
        assertTrue(result.getActive());
    }

    @Test
    void update_ChangesFieldsAndExpression() {
        Formula existing = new Formula();
        existing.setId(10L);
        existing.setUser(user);
        existing.setFields(new ArrayList<>());
        existing.setActive(false);

        when(formulas.findById(10L)).thenReturn(Optional.of(existing));
        when(formulas.save(any(Formula.class))).thenAnswer(inv -> inv.getArgument(0));

        FormulaRequest req = new FormulaRequest();
        req.setName("Новое имя");
        req.setExpression("A * B");

        FormulaFieldDto f = new FormulaFieldDto();
        f.setLabel("Цена");
        f.setVariable("C");
        req.setFields(List.of(f));

        Formula result = formulaService.update("u@u.com", 10L, req);

        assertEquals("Новое имя", result.getName());
        assertEquals("A * B", result.getExpression());
        assertEquals(1, result.getFields().size());
    }

    @Test
    void activate_DeactivatesOthers() {
        Formula f1 = new Formula(); f1.setId(1L); f1.setUser(user); f1.setActive(true);
        Formula f2 = new Formula(); f2.setId(2L); f2.setUser(user); f2.setActive(false);

        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(formulas.findByUserIdOrderByCreatedAtAsc(1L)).thenReturn(List.of(f1, f2));
        when(formulas.save(any(Formula.class))).thenAnswer(inv -> inv.getArgument(0));

        formulaService.activate("u@u.com", 2L);

        assertFalse(f1.getActive());
        assertTrue(f2.getActive());
    }

    @Test
    void delete_RemovesFormula() {
        Formula f = new Formula(); f.setId(3L); f.setUser(user);
        when(formulas.findById(3L)).thenReturn(Optional.of(f));

        formulaService.delete("u@u.com", 3L);

        verify(formulas).delete(f);
    }
}