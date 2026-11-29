package com.flipcount.service;

import com.flipcount.dto.DealRequest;
import com.flipcount.entity.*;
import com.flipcount.repository.DealRepository;
import com.flipcount.repository.ProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DealService {

    private final DealRepository deals;
    private final ProfileRepository profiles;
    private final FormulaService formulaService;
    private final CraftService craftService;

    public DealService(DealRepository deals,
                       ProfileRepository profiles,
                       FormulaService formulaService,
                       CraftService craftService) {
        this.deals = deals;
        this.profiles = profiles;
        this.formulaService = formulaService;
        this.craftService = craftService;
    }

    public record CraftCalculation(BigDecimal profit, BigDecimal buyPrice, BigDecimal sellPrice) {}

    public Deal create(String email, DealRequest req) {
        Profile profile = profiles.findById(req.getProfileId())
                .orElseThrow(() -> new IllegalArgumentException("Профиль не найден"));
        if (!profile.getUser().getEmail().equals(email))
            throw new IllegalArgumentException("Нет доступа");

        Formula formula = req.getFormulaId() != null
                ? formulaService.getOne(email, req.getFormulaId())
                : formulaService.getActive(email);
        if (formula == null) throw new IllegalArgumentException("Нет активной формулы");

        // --- ОТЛАДКА CREATE ---
        System.out.println("=== DEBUG CREATE ===");
        System.out.println("Formula ID: " + formula.getId());
        System.out.println("Formula Name: " + formula.getName());
        System.out.println("Is Craft: " + formula.getIsCraft());
        System.out.println("Craft ID: " + formula.getCraftId());
        System.out.println("Values: " + req.getValues());
        System.out.println("Multiplier: " + req.getMultiplier());
        // ----------------------

        int multiplier = req.getMultiplier() != null && req.getMultiplier() > 0 ? req.getMultiplier() : 1;

        BigDecimal profit, buyPrice, sellPrice;

        if (Boolean.TRUE.equals(formula.getIsCraft()) && formula.getCraftId() != null) {
            Craft craft = craftService.getOne(email, formula.getCraftId());
            CraftCalculation calc = calculateCraft(craft, req.getValues(), multiplier);
            profit = calc.profit();
            buyPrice = calc.buyPrice();
            sellPrice = calc.sellPrice();
        } else {
            profit = calculateProfit(formula.getExpression(), req.getValues());
            List<FormulaField> fields = formula.getFields().stream()
                    .sorted(Comparator.comparing(FormulaField::getDisplayOrder))
                    .collect(Collectors.toList());

            buyPrice = BigDecimal.ZERO;
            sellPrice = BigDecimal.ZERO;

            if (fields.size() >= 2) {
                FormulaField buyField = fields.stream()
                        .filter(f -> f.getLabel().toLowerCase().contains("покуп") || f.getVariable().equals("A"))
                        .findFirst().orElse(fields.get(0));
                FormulaField sellField = fields.stream()
                        .filter(f -> f.getLabel().toLowerCase().contains("продаж") || f.getVariable().equals("B"))
                        .findFirst().orElse(fields.get(1));

                buyPrice = getValue(req.getValues(), buyField.getVariable());
                sellPrice = getValue(req.getValues(), sellField.getVariable());
            }
        }

        Deal deal = Deal.builder()
                .buyPrice(buyPrice)
                .sellPrice(sellPrice)
                .profit(profit)
                .formulaUsed(formula.getName())
                .profile(profile)
                .build();

        return deals.save(deal);
    }

    public Map<String, BigDecimal> preview(String email, DealRequest req) {
        Profile profile = profiles.findById(req.getProfileId())
                .orElseThrow(() -> new IllegalArgumentException("Профиль не найден"));
        if (!profile.getUser().getEmail().equals(email))
            throw new IllegalArgumentException("Нет доступа");

        Formula formula = req.getFormulaId() != null
                ? formulaService.getOne(email, req.getFormulaId())
                : formulaService.getActive(email);

        if (formula == null) return Map.of("profit", BigDecimal.ZERO);

        // --- ОТЛАДКА PREVIEW ---
        System.out.println("=== DEBUG PREVIEW ===");
        System.out.println("Formula ID: " + formula.getId());
        System.out.println("Is Craft: " + formula.getIsCraft());
        System.out.println("Craft ID: " + formula.getCraftId());
        System.out.println("Values: " + req.getValues());
        System.out.println("Multiplier: " + req.getMultiplier());
        // -----------------------

        int multiplier = req.getMultiplier() != null && req.getMultiplier() > 0 ? req.getMultiplier() : 1;
        BigDecimal profit;

        if (Boolean.TRUE.equals(formula.getIsCraft()) && formula.getCraftId() != null) {
            Craft craft = craftService.getOne(email, formula.getCraftId());
            profit = calculateCraft(craft, req.getValues(), multiplier).profit();
        } else {
            profit = calculateProfit(formula.getExpression(), req.getValues());
        }
        return Map.of("profit", profit);
    }

    /**
     * Расчет крафта с поддержкой дробных лотов.
     * Если произведено 3 шт, а лот = 2 шт, то это 1.5 лота.
     * Выручка = 1.5 * цена_лота.
     */
    public CraftCalculation calculateCraft(Craft craft, Map<String, BigDecimal> values, int multiplier) {
        System.out.println("=== DEBUG calculateCraft ===");
        System.out.println("Craft Name: " + craft.getName());
        System.out.println("Multiplier: " + multiplier);

        // 1. Затраты на сырье (умножаем на multiplier)
        BigDecimal costPerCraft = calculateMaterialCosts(craft, values);
        BigDecimal totalCost = costPerCraft.multiply(BigDecimal.valueOf(multiplier));

        System.out.println("Cost per craft: " + costPerCraft);
        System.out.println("Total cost: " + totalCost);

        // Находим узел продажи
        CraftNode saleNode = craft.getNodes().stream()
                .filter(n -> Boolean.TRUE.equals(n.getIsSalePoint()))
                .findFirst().orElse(null);

        if (saleNode == null) {
            System.out.println("ERROR: Sale node not found!");
            return new CraftCalculation(totalCost.negate().setScale(2, RoundingMode.HALF_UP), totalCost.setScale(2, RoundingMode.HALF_UP), BigDecimal.ZERO);
        }

        // 2. Находим ребро, ведущее в узел продажи
        CraftEdge saleEdge = craft.getEdges().stream()
                .filter(e -> e.getToNodeId().equals(saleNode.getId()))
                .findFirst().orElse(null);

        if (saleEdge == null) {
            System.out.println("ERROR: Sale edge not found!");
            return new CraftCalculation(totalCost.negate().setScale(2, RoundingMode.HALF_UP), totalCost.setScale(2, RoundingMode.HALF_UP), BigDecimal.ZERO);
        }

        // Сколько штук производится за 1 крафт (output производителя)
        int unitsPerCraft = 1;
        CraftNode producer = craft.getNodes().stream()
                .filter(n -> n.getId().equals(saleEdge.getFromNodeId()))
                .findFirst().orElse(null);
        if (producer != null && producer.getOutput() != null) {
            unitsPerCraft = producer.getOutput();
        }

        // Сколько штук в одном лоте (quantity ребра продажи)
        int itemsInLot = saleEdge.getQuantity() != null ? saleEdge.getQuantity() : 1;

        // Общее количество произведенного товара
        int totalProduced = multiplier * unitsPerCraft;

        // Количество лотов (дробное, чтобы не терять остаток)
        BigDecimal totalLots = BigDecimal.valueOf(totalProduced)
                .divide(BigDecimal.valueOf(itemsInLot), 4, RoundingMode.HALF_UP);

        // Цена за лот (из поля SALE_PRICE_LOT или из узла)
        BigDecimal pricePerLot = (values != null && values.get("SALE_PRICE_LOT") != null)
                ? values.get("SALE_PRICE_LOT")
                : saleNode.getSalePrice();

        if (pricePerLot == null) pricePerLot = BigDecimal.ZERO;

        System.out.println("Units per craft: " + unitsPerCraft);
        System.out.println("Items in lot: " + itemsInLot);
        System.out.println("Total produced: " + totalProduced);
        System.out.println("Total lots: " + totalLots);
        System.out.println("Price per lot: " + pricePerLot);

        // Выручка и прибыль
        BigDecimal revenue = pricePerLot.multiply(totalLots).setScale(2, RoundingMode.HALF_UP);
        BigDecimal profit = revenue.subtract(totalCost).setScale(2, RoundingMode.HALF_UP);

        System.out.println("Revenue: " + revenue);
        System.out.println("Profit: " + profit);

        return new CraftCalculation(profit, totalCost.setScale(2, RoundingMode.HALF_UP), revenue);
    }

    /**
     * Считает стоимость базового сырья для 1 крафта.
     * Берет только узлы без входящих связей (начало цепочки).
     * Приоритет цен: сначала берем из введенных значений (values),
     * если там 0 или пусто — берем из формулы (node.getItemPrice()).
     */
    private BigDecimal calculateMaterialCosts(Craft craft, Map<String, BigDecimal> values) {
        BigDecimal costs = BigDecimal.ZERO;

        // Собираем ID всех узлов, у которых есть входящие связи (они не являются базовым сырьем)
        List<Long> intermediateNodeIds = craft.getEdges().stream()
                .map(CraftEdge::getToNodeId)
                .collect(Collectors.toList());

        for (CraftNode node : craft.getNodes()) {
            // Пропускаем узел продажи
            if (Boolean.TRUE.equals(node.getIsSalePoint())) continue;
            // Пропускаем промежуточные узлы (у них есть входящие связи)
            if (intermediateNodeIds.contains(node.getId())) continue;

            // Количество сырья для 1 крафта (из исходящего ребра)
            int qtyPerCraft = 1;
            for (CraftEdge edge : craft.getEdges()) {
                if (edge.getFromNodeId().equals(node.getId())) {
                    qtyPerCraft = edge.getQuantity() != null ? edge.getQuantity() : 1;
                    break;
                }
            }

            // Цена за штуку: приоритет у введенного значения, если оно > 0
            BigDecimal inputPrice = (values != null && values.get(node.getVariable()) != null)
                    ? values.get(node.getVariable())
                    : BigDecimal.ZERO;
            BigDecimal formulaPrice = node.getItemPrice() != null ? node.getItemPrice() : BigDecimal.ZERO;

            // Если пользователь ввел цену (>0) — берем её, иначе из формулы
            BigDecimal pricePerUnit = inputPrice.compareTo(BigDecimal.ZERO) > 0 ? inputPrice : formulaPrice;

            // Стоимость = Цена за шт * количество шт на 1 крафт
            costs = costs.add(pricePerUnit.multiply(BigDecimal.valueOf(qtyPerCraft)));
        }
        return costs;
    }

    private BigDecimal getValue(Map<String, BigDecimal> values, String key) {
        return (values != null && values.get(key) != null) ? values.get(key) : BigDecimal.ZERO;
    }

    private BigDecimal calculateProfit(String expression, Map<String, BigDecimal> values) {
        if (expression == null || values == null || values.isEmpty()) return BigDecimal.ZERO;

        String cleanExpr = expression.split("=")[0].trim();
        String replaced = cleanExpr;

        // Сортируем переменные по длине (сначала длинные SALE_PRICE_LOT, потом A, B)
        List<String> keys = values.keySet().stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .collect(Collectors.toList());

        for (String key : keys) {
            BigDecimal val = values.get(key);
            if (val == null) val = BigDecimal.ZERO;
            replaced = replaced.replace(key, val.toString());
        }

        replaced = replaced.replace("×", "*").replace("÷", "/").replace("−", "-").replace("—", "-").replace(",", ".");

        try {
            return BigDecimal.valueOf(eval(replaced)).setScale(2, RoundingMode.HALF_UP);
        } catch (Exception e) {
            throw new IllegalArgumentException("Ошибка в формуле '" + replaced + "': " + e.getMessage());
        }
    }

    private double eval(final String str) {
        return new Object() {
            int pos = -1, ch;
            void nextChar() { ch = (++pos < str.length()) ? str.charAt(pos) : -1; }
            boolean eat(int charToEat) {
                while (ch == ' ') nextChar();
                if (ch == charToEat) { nextChar(); return true; }
                return false;
            }
            double parse() {
                nextChar();
                double x = parseExpression();
                if (pos < str.length()) throw new RuntimeException("Неожиданный символ: " + (char) ch);
                return x;
            }
            double parseExpression() {
                double x = parseTerm();
                for (;;) {
                    if (eat('+')) x += parseTerm();
                    else if (eat('-')) x -= parseTerm();
                    else return x;
                }
            }
            double parseTerm() {
                double x = parseFactor();
                for (;;) {
                    if (eat('*')) x *= parseFactor();
                    else if (eat('/')) x /= parseFactor();
                    else return x;
                }
            }
            double parseFactor() {
                if (eat('+')) return parseFactor();
                if (eat('-')) return -parseFactor();
                double x;
                int startPos = this.pos;
                if (eat('(')) {
                    x = parseExpression();
                    eat(')');
                } else if ((ch >= '0' && ch <= '9') || ch == '.') {
                    while ((ch >= '0' && ch <= '9') || ch == '.') nextChar();
                    x = Double.parseDouble(str.substring(startPos, this.pos));
                } else {
                    throw new RuntimeException("Неожиданный символ: " + (char) ch);
                }
                return x;
            }
        }.parse();
    }

    public List<Deal> listByProfile(String email, Long profileId) {
        Profile profile = profiles.findById(profileId).orElseThrow(() -> new IllegalArgumentException("Профиль не найден"));
        if (!profile.getUser().getEmail().equals(email)) throw new IllegalArgumentException("Нет доступа");
        return deals.findByProfileIdOrderByCreatedAtDesc(profileId);
    }

    public void delete(String email, Long dealId) {
        Deal deal = deals.findById(dealId).orElseThrow(() -> new IllegalArgumentException("Сделка не найдена"));
        if (!deal.getProfile().getUser().getEmail().equals(email)) throw new IllegalArgumentException("Нет доступа");
        deals.delete(deal);
    }

    @Transactional
    public void deleteBatch(String email, List<Long> ids) {
        for (Long id : ids) {
            Deal deal = deals.findById(id).orElse(null);
            if (deal == null) continue;
            if (!deal.getProfile().getUser().getEmail().equals(email)) continue;
            deals.delete(deal);
        }
    }
}