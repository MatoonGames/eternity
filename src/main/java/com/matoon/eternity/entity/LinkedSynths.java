package com.matoon.eternity.entity;

import lucraft.mods.lucraftcore.superpowers.abilities.predicates.AbilityCondition;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;

/**
 * Whether at least {@code atLeast} synthezoids answer to the ability's holder ({@link SynthLink}). The glasses' power
 * unlocks a slot on its bar for each, up to five; the rest are in the link's window. 1.20 had this as a Palladium
 * condition ({@code eternity:linked_synths}); here it is a Lucraft {@link AbilityCondition}, added in code to the
 * glasses' slot abilities. The server counts the roster itself; a client goes by {@link #clientCount}, which the link's
 * menu message keeps up to date.
 */
public class LinkedSynths extends AbilityCondition {

    /** Client: how many answer to the local player, as the last {@code MsgSynthMenu} said. */
    public static int clientCount;

    public LinkedSynths(int atLeast) {
        super(ability -> ability.getEntity() instanceof EntityPlayerMP
                        ? SynthLink.count(ability.getEntity().getUniqueID()) >= atLeast
                        : ability.getEntity() != null && ability.getEntity().world.isRemote && clientCount >= atLeast,
                new TextComponentString("Needs " + atLeast + " linked synthezoid" + (atLeast == 1 ? "" : "s")));
    }

    /** Nothing to register: kept for the 1.20 call site. */
    public static void register() {
    }
}
