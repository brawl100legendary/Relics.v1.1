package dev.divinerelics.model;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public enum RelicType {
    DIVINE_JUSTICE("divine_justice", "§6§lDivine Justice", false, List.of(
            "§7Божественное копьё возмездия",
            "§eЛКМ: §fРывок по взгляду (5 зарядов, КД 10с)",
            "§7Усиливается при падении • Без траты сытости"
    )),
    PHOENIX("phoenix", "§c§lРеликвия Феникса", true, List.of(
            "§6Стихия: §cОгонь",
            "§7Пассив: §f+20% урона по горящим, огненное кольцо",
            "§eПКМ: §fМетеорит (КД 15с, -30% прочности щита)",
            "§eShift + ПКМ: §fВозрождение (КД 60с)"
    )),
    ABYSS("abyss", "§5§lРеликвия Бездны", true, List.of(
            "§6Стихия: §5Пустота",
            "§7Пассив: §f10% вампиризм",
            "§eПКМ: §fРазлом (КД 20с, притяжение + взрыв 60)",
            "§eShift + ПКМ: §fИсчезновение (КД 45с)"
    )),
    THUNDER("thunder", "§b§lРеликвия Громовержца", true, List.of(
            "§6Стихия: §bМолния",
            "§7Пассив: §fКаждая 3-я атака — разряд (15 урона)",
            "§eПКМ: §fКара небес (КД 18с, стан 1.5с + цепь)",
            "§eShift + ПКМ: §fГромовой рывок (КД 25с, 8 блоков)"
    )),
    FROST("frost", "§3§lРеликвия Ледяного Короля", true, List.of(
            "§6Стихия: §bЛёд",
            "§7Пассив: §fАтакующие получают Замедление I (2с)",
            "§eПКМ: §fЛедяная тюрьма (КД 22с, обездвиживание 2с)",
            "§eShift + ПКМ: §fАбсолютный ноль (КД 55с)"
    )),
    CHRONOS("chronos", "§e§lРеликвия Хроноса", true, List.of(
            "§6Стихия: §eВремя",
            "§7Пассив: §f10% шанс выжить с 4 сердцами (КД 120с)",
            "§eПКМ: §fОстановка времени (КД 40с)",
            "§eShift + ПКМ: §fВозврат времени (КД 60с)"
    )),
    FIST_OF_FORTITUDE("fist_of_fortitude", "§a§lКулак стойкости", false, List.of(
            "§7Щит-перчатка • §aНеразрушаемый",
            "§7+2 Сердца • +3 Брони • +2 Стойкости брони",
            "§eЛКМ (ведущая рука): §fОтброс игроков + Реген II (4с, КД 20с)",
            "§eShift + ПКМ (любая рука): §fМеню тотемов (до 4 шт.)",
            "§aТотемы: §f0/4 §7(активируются автоматически при смерти)"
    )),
    MAGNETIC_TNT_MINECART("magnetic_tnt_minecart", "§c§lМагнитная §9§lТНТ-вагонетка", false, List.of(
            "§7Красно-синяя взрывная вагонетка",
            "§eВзрыв: §fНе ломает блоки, наносит урон",
            "§7и притягивает всех игроков к эпицентру"
    )),
    CHAOS_TNT_MINECART("chaos_tnt_minecart", "§8§lХаосная §d§lТНТ-вагонетка §f§l(?)", false, List.of(
            "§7Чёрная вагонетка хаоса со знаком вопроса",
            "§eВзрыв (50/50): §fСлабость III (15с)",
            "§fили Отравление III (15с) всем врагам вокруг"
    )),
    POISON_COBWEB("poison_cobweb", "§2§lЯдовитая паутина", false, List.of(
            "§7Накладывает §aОтравление III§7, пока игрок внутри",
            "§7Сохраняет NBT при установке и добыче",
            "§8Крафт: 1 Паучий глаз + 2 Паутины = 2 шт."
    ));

    private final String id;
    private final String displayName;
    private final boolean bookRelic;
    private final List<String> lore;

    RelicType(String id, String displayName, boolean bookRelic, List<String> lore) {
        this.id = id;
        this.displayName = displayName;
        this.bookRelic = bookRelic;
        this.lore = lore;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isBookRelic() {
        return bookRelic;
    }

    public List<String> getLore() {
        return lore;
    }

    public static Optional<RelicType> fromId(String raw) {
        if (raw == null) return Optional.empty();
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(t -> t.id.equals(norm) || t.name().toLowerCase(Locale.ROOT).equals(norm))
                .findFirst();
    }
}
