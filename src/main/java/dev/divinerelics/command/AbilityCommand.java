package dev.divinerelics.command;

import dev.divinerelics.ability.DivineJusticeHandler;
import dev.divinerelics.ability.FistOfFortitudeHandler;
import dev.divinerelics.ability.RelicAbilityManager;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.model.RelicType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

public final class AbilityCommand implements CommandExecutor {

    private final ItemFactory items;
    private final DivineJusticeHandler divineJustice;
    private final RelicAbilityManager relicAbilities;
    private final FistOfFortitudeHandler fistHandler;
    private final boolean secondary;

    public AbilityCommand(
            ItemFactory items,
            DivineJusticeHandler divineJustice,
            RelicAbilityManager relicAbilities,
            FistOfFortitudeHandler fistHandler,
            boolean secondary
    ) {
        this.items = items;
        this.divineJustice = divineJustice;
        this.relicAbilities = relicAbilities;
        this.fistHandler = fistHandler;
        this.secondary = secondary;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cКоманда доступна только игрокам.");
            return true;
        }
        Optional<RelicType> held = items.getHeldRelic(player);
        if (held.isEmpty()) {
            player.sendMessage("§cВозьмите реликвию, Divine Justice или Кулак стойкости в руку.");
            return true;
        }
        RelicType type = held.get();
        if (type == RelicType.DIVINE_JUSTICE) {
            divineJustice.triggerDash(player);
        } else if (type == RelicType.FIST_OF_FORTITUDE) {
            if (secondary) {
                ItemStack main = player.getInventory().getItemInMainHand();
                boolean inMain = items.identify(main).map(t -> t == RelicType.FIST_OF_FORTITUDE).orElse(false);
                EquipmentSlot slot = inMain ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
                ItemStack fist = inMain ? main : player.getInventory().getItemInOffHand();
                fistHandler.openTotemMenu(player, slot, fist);
            } else {
                fistHandler.triggerShockwave(player);
            }
        } else if (type.isBookRelic()) {
            relicAbilities.triggerAbility(player, type, secondary);
        }
        return true;
    }
}
