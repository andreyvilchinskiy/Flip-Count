package com.flipcount.service;

import com.flipcount.dto.CraftEdgeDto;
import com.flipcount.dto.CraftNodeDto;
import com.flipcount.dto.CraftRequest;
import com.flipcount.entity.Craft;
import com.flipcount.entity.Formula;
import com.flipcount.entity.User;
import com.flipcount.repository.CraftRepository;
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
class CraftServiceTest {

    @Mock private CraftRepository crafts;
    @Mock private UserRepository users;
    @Mock private FormulaRepository formulas;
    @InjectMocks private CraftService craftService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setEmail("u@u.com");
    }

    @Test
    void create_SavesCraftAndFormula() {
        when(users.findByEmail("u@u.com")).thenReturn(Optional.of(user));
        when(crafts.save(any(Craft.class))).thenAnswer(inv -> {
            Craft c = inv.getArgument(0);
            if (c.getId() == null) c.setId(10L);
            return c;
        });
        when(formulas.save(any(Formula.class))).thenAnswer(inv -> {
            Formula f = inv.getArgument(0);
            if (f.getId() == null) f.setId(20L);
            return f;
        });
        when(formulas.findByUserIdOrderByCreatedAtAsc(1L)).thenReturn(Collections.emptyList());

        CraftRequest req = new CraftRequest();
        req.setName("Крафт");
        req.setFormula("(A*3 + B*2) * 2 = D");
        req.setMultiplier(1);

        CraftNodeDto n1 = new CraftNodeDto(); n1.setId(1L); n1.setVariable("A"); n1.setLabel("Клей"); n1.setOutput(1);
        CraftNodeDto n2 = new CraftNodeDto(); n2.setId(2L); n2.setVariable("B"); n2.setLabel("Бумага"); n2.setOutput(1);
        CraftNodeDto n3 = new CraftNodeDto(); n3.setId(3L); n3.setVariable("C"); n3.setLabel("Картон"); n3.setOutput(4);
        CraftNodeDto n4 = new CraftNodeDto(); n4.setId(4L); n4.setVariable("D"); n4.setLabel("Продажа"); n4.setIsSalePoint(true);
        req.setNodes(List.of(n1, n2, n3, n4));

        CraftEdgeDto e1 = new CraftEdgeDto(); e1.setFromNodeId(1L); e1.setToNodeId(3L); e1.setQuantity(3);
        CraftEdgeDto e2 = new CraftEdgeDto(); e2.setFromNodeId(2L); e2.setToNodeId(3L); e2.setQuantity(2);
        CraftEdgeDto e3 = new CraftEdgeDto(); e3.setFromNodeId(3L); e3.setToNodeId(4L); e3.setQuantity(2);
        req.setEdges(List.of(e1, e2, e3));

        Craft result = craftService.create("u@u.com", req);

        assertNotNull(result);
        assertEquals(10L, result.getId());
        assertNotNull(result.getFormulaId());
    }

    @Test
    void getOne_NoAccess_ThrowsException() {
        User owner = new User(); owner.setEmail("owner@test.com");
        Craft craft = new Craft(); craft.setId(1L); craft.setUser(owner);

        when(crafts.findById(1L)).thenReturn(Optional.of(craft));

        assertThrows(IllegalArgumentException.class,
                () -> craftService.getOne("other@test.com", 1L));
    }

    @Test
    void delete_RemovesCraftAndFormula() {
        Craft craft = new Craft(); craft.setId(10L); craft.setUser(user); craft.setFormulaId(20L);
        Formula formula = new Formula(); formula.setId(20L);

        when(crafts.findById(10L)).thenReturn(Optional.of(craft));
        when(formulas.findById(20L)).thenReturn(Optional.of(formula));

        craftService.delete("u@u.com", 10L);

        verify(formulas).delete(formula);
        verify(crafts).delete(craft);
    }
}