package com.flipcount.service;

import com.flipcount.dto.DealRequest;
import com.flipcount.entity.*;
import com.flipcount.repository.DealRepository;
import com.flipcount.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DealServiceTest {

    @Mock private DealRepository deals;
    @Mock private ProfileRepository profiles;
    @Mock private FormulaService formulaService;
    @Mock private CraftService craftService;
    @InjectMocks private DealService dealService;

    private Profile profile;
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setEmail("test@test.com");
        profile = new Profile();
        profile.setUser(user);
        profile.setId(1L);
    }

    @Test
    void create_SimpleFormula_CalculatesProfit() {
        Formula formula = new Formula();
        formula.setId(1L);
        formula.setName("Простая");
        formula.setExpression("B - A - B*0.1");
        formula.setIsCraft(false);

        FormulaField ff1 = new FormulaField(); ff1.setLabel("Покупка"); ff1.setVariable("A"); ff1.setDisplayOrder(0);
        FormulaField ff2 = new FormulaField(); ff2.setLabel("Продажа"); ff2.setVariable("B"); ff2.setDisplayOrder(1);
        formula.setFields(List.of(ff1, ff2));

        when(profiles.findById(1L)).thenReturn(Optional.of(profile));
        when(formulaService.getOne("test@test.com", 1L)).thenReturn(formula);
        when(deals.save(any(Deal.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, BigDecimal> values = Map.of("A", new BigDecimal("100"), "B", new BigDecimal("200"));

        DealRequest req = new DealRequest();
        req.setProfileId(1L);
        req.setFormulaId(1L);
        req.setValues(values);
        req.setMultiplier(1);

        Deal result = dealService.create("test@test.com", req);

        assertEquals(new BigDecimal("80.00"), result.getProfit());
        assertEquals(new BigDecimal("100"), result.getBuyPrice());
        assertEquals(new BigDecimal("200"), result.getSellPrice());
    }

    @Test
    void create_CraftWithMultiplier_CalculatesProfitCorrectly() {
        Craft craft = buildCraft();
        Formula formula = new Formula();
        formula.setId(2L);
        formula.setName("Крафт");
        formula.setIsCraft(true);
        formula.setCraftId(10L);

        when(profiles.findById(1L)).thenReturn(Optional.of(profile));
        when(formulaService.getOne("test@test.com", 2L)).thenReturn(formula);
        when(craftService.getOne("test@test.com", 10L)).thenReturn(craft);
        when(deals.save(any(Deal.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, BigDecimal> values = Map.of(
                "A", new BigDecimal("10"),
                "B", new BigDecimal("5"),
                "SALE_PRICE_LOT", new BigDecimal("100")
        );

        DealRequest req = new DealRequest();
        req.setProfileId(1L);
        req.setFormulaId(2L);
        req.setValues(values);
        req.setMultiplier(2);

        Deal result = dealService.create("test@test.com", req);

        assertEquals(new BigDecimal("320.00"), result.getProfit());
        assertEquals(new BigDecimal("80.00"), result.getBuyPrice());
        assertEquals(new BigDecimal("400.00"), result.getSellPrice());
    }

    @Test
    void preview_Craft_DoesNotSaveDeal() {
        Craft craft = buildCraft();
        Formula formula = new Formula();
        formula.setId(2L);
        formula.setIsCraft(true);
        formula.setCraftId(10L);

        when(profiles.findById(1L)).thenReturn(Optional.of(profile));
        when(formulaService.getOne("test@test.com", 2L)).thenReturn(formula);
        when(craftService.getOne("test@test.com", 10L)).thenReturn(craft);

        Map<String, BigDecimal> values = Map.of(
                "A", BigDecimal.TEN, "B", BigDecimal.ONE, "SALE_PRICE_LOT", new BigDecimal("50")
        );

        DealRequest req = new DealRequest();
        req.setProfileId(1L);
        req.setFormulaId(2L);
        req.setValues(values);
        req.setMultiplier(1);

        Map<String, BigDecimal> result = dealService.preview("test@test.com", req);

        assertTrue(result.containsKey("profit"));
        verify(deals, never()).save(any());
    }

    @Test
    void create_NoActiveFormula_ThrowsException() {
        when(profiles.findById(1L)).thenReturn(Optional.of(profile));
        when(formulaService.getOne("test@test.com", 1L)).thenReturn(null);

        DealRequest req = new DealRequest();
        req.setProfileId(1L);
        req.setFormulaId(1L);

        assertThrows(IllegalArgumentException.class, () -> dealService.create("test@test.com", req));
    }

    private Craft buildCraft() {
        Craft craft = new Craft();
        craft.setId(10L);
        craft.setName("Тестовый крафт");

        CraftNode nodeA = new CraftNode(); nodeA.setId(1L); nodeA.setVariable("A"); nodeA.setIsSalePoint(false);
        CraftNode nodeB = new CraftNode(); nodeB.setId(2L); nodeB.setVariable("B"); nodeB.setIsSalePoint(false);
        CraftNode nodeC = new CraftNode(); nodeC.setId(3L); nodeC.setVariable("C"); nodeC.setOutput(4); nodeC.setIsSalePoint(false);
        CraftNode nodeSale = new CraftNode(); nodeSale.setId(4L); nodeSale.setVariable("D"); nodeSale.setIsSalePoint(true);

        craft.setNodes(List.of(nodeA, nodeB, nodeC, nodeSale));

        CraftEdge eA = new CraftEdge(); eA.setFromNodeId(1L); eA.setToNodeId(3L); eA.setQuantity(3);
        CraftEdge eB = new CraftEdge(); eB.setFromNodeId(2L); eB.setToNodeId(3L); eB.setQuantity(2);
        CraftEdge eSale = new CraftEdge(); eSale.setFromNodeId(3L); eSale.setToNodeId(4L); eSale.setQuantity(2);
        craft.setEdges(List.of(eA, eB, eSale));

        return craft;
    }
}