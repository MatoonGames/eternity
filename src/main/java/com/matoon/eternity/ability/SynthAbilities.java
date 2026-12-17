package com.matoon.eternity.ability;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.entity.SynthDensity;
import com.matoon.eternity.entity.SynthEnergy;
import com.matoon.eternity.entity.SynthLink;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.item.EternityItems;
import com.matoon.eternity.item.ItemSynthGlasses;
import com.matoon.eternity.soul.Bodies;
import lucraft.mods.lucraftcore.superpowers.abilities.Ability;
import lucraft.mods.lucraftcore.superpowers.abilities.AbilityAction;
import lucraft.mods.lucraftcore.superpowers.abilities.AbilityConstant;
import lucraft.mods.lucraftcore.superpowers.abilities.AbilityEntry;
import lucraft.mods.lucraftcore.superpowers.abilities.AbilityFlight;
import lucraft.mods.lucraftcore.superpowers.abilities.AbilityHeld;
import lucraft.mods.lucraftcore.superpowers.abilities.AbilityToggle;
import lucraft.mods.lucraftcore.superpowers.abilities.supplier.AbilityContainer;
import lucraft.mods.lucraftcore.superpowers.abilities.supplier.IAbilityProvider;
import lucraft.mods.lucraftcore.util.abilitybar.EnumAbilityBarColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * The synthezoid's powers, as Lucraft abilities (1.20's Palladium powers {@code eternity:synthezoid} and
 * {@code eternity:synth_link}). They come through a context of their own, decided the same way on both sides (the client
 * by {@link Bodies#CLIENT}): a player living in a synthezoid has the body's, and one wearing the Link Glasses
 * ({@link ItemSynthGlasses}, itself the provider) has the link; one doing both has both.
 * <ul>
 * <li><b>Synthezoid</b> ({@link Menu}): opens the power menu (1.20's powers-screen tab, a screen of its own here).</li>
 * <li><b>Stone Beam</b> ({@link Beam}, held): {@code /eternity synthbeam start|stop}.</li>
 * <li><b>Human Projection</b>, <b>Intangible</b>, <b>Dense</b> ({@link Projection}, {@link Phase}, {@link Density}):
 * toggles whose "on" mirrors the body's own state in its look.</li>
 * <li><b>Flight</b> ({@link Flight}): Lucraft's hero flight, cut while the power fails, slowed while dense.</li>
 * <li><b>Vibranium Body</b> ({@link Vibranium}): shown, not pressed; {@code entity.SynthArmor} does the work.</li>
 * <li><b>Synthezoid Link</b> ({@link Link}): opens the glasses' screen ({@code /eternity synths}).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class SynthAbilities {

    public static Ability.EnumAbilityContext CONTEXT;

    private static final Body BODY = new Body(false), BODY_AND_LINK = new Body(true);

    private SynthAbilities() {
    }

    @SubscribeEvent
    public static void onRegisterAbilities(RegistryEvent.Register<AbilityEntry> event) {
        event.getRegistry().registerAll(entry(Menu.class, "synthezoid"), entry(Beam.class, "synth_beam"), entry(Projection.class, "synth_projection"),
                entry(Phase.class, "synth_phase"), entry(Density.class, "synth_density"), entry(Flight.class, "synth_flight"),
                entry(Vibranium.class, "synth_vibranium"), entry(Link.class, "synth_link"));
    }

    private static AbilityEntry entry(Class<? extends Ability> type, String name) {
        return new AbilityEntry(type, new ResourceLocation(Eternity.MODID, name));
    }

    /** In pre-init, before any entity is made. */
    public static void register() {
        Ability.addAbilityContext("ETERNITY_SYNTH");
        CONTEXT = Ability.EnumAbilityContext.valueOf("ETERNITY_SYNTH");
        Ability.registerSupplier(CONTEXT, SynthAbilities::provider, AbilityContainer::new);
    }

    @Nullable
    private static IAbilityProvider provider(EntityLivingBase entity) {
        if (!(entity instanceof EntityPlayer) || !com.matoon.eternity.EternityConfig.synthezoids.enabled) {
            return null;
        }
        boolean synth = Bodies.inSynth(entity), glasses = ItemSynthGlasses.worn(entity);
        return synth ? (glasses ? BODY_AND_LINK : BODY) : glasses ? EternityItems.SYNTH_GLASSES : null;
    }

    /** Whether their synthezoid flight is on. Either side. */
    public static boolean flying(EntityPlayer player) {
        for (Ability ability : Ability.getAbilities(player)) {
            if (ability instanceof Flight && ability.isUnlocked() && ability.isEnabled()) {
                return true;
            }
        }
        return false;
    }

    /** What a synthezoid's body gives, and the glasses' link with it if they are worn. */
    private static final class Body implements IAbilityProvider {
        private final boolean link;

        Body(boolean link) {
            this.link = link;
        }

        @Override
        public Ability.AbilityMap addDefaultAbilities(EntityLivingBase entity, Ability.AbilityMap map, Ability.EnumAbilityContext context) {
            map.put("synthezoid", new Menu(entity).setDataValue(Ability.BAR_COLOR, EnumAbilityBarColor.YELLOW));
            map.put("synth_beam", new Beam(entity).setDataValue(Ability.BAR_COLOR, EnumAbilityBarColor.RED));
            map.put("synth_projection", new Projection(entity).setDataValue(Ability.BAR_COLOR, EnumAbilityBarColor.BLUE));
            map.put("synth_phase", new Phase(entity).setDataValue(Ability.BAR_COLOR, EnumAbilityBarColor.LIGHT_BLUE));
            map.put("synth_density", new Density(entity).setDataValue(Ability.BAR_COLOR, EnumAbilityBarColor.GRAY));
            map.put("synth_flight", new Flight(entity).setDataValue(AbilityFlight.SPEED, 1.1F).setDataValue(AbilityFlight.SPRINT_SPEED, 2.5F));
            map.put("synth_vibranium", new Vibranium(entity));
            if (link) {
                EternityItems.SYNTH_GLASSES.addDefaultAbilities(entity, map, context);
            }
            return map;
        }
    }

    @SideOnly(Side.CLIENT)
    static void icon(Minecraft mc, ResourceLocation icon, int x, int y) {
        GlStateManager.pushMatrix();
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        mc.getTextureManager().bindTexture(icon);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, 16, 16, 16, 16);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(Eternity.MODID, "textures/abilities/" + name + ".png");
    }

    @Nullable
    private static EntityPlayerMP server(EntityLivingBase entity) {
        return entity instanceof EntityPlayerMP ? (EntityPlayerMP) entity : null;
    }

    // ------------------------------------------------------------------ the abilities

    /** The power menu: vitals, abilities, power and cells, identity. Its icon is the body's face. */
    public static class Menu extends AbilityAction {
        public Menu(EntityLivingBase entity) {
            super(entity);
        }

        @Override
        public boolean action() {
            EntityPlayerMP player = server(entity);
            if (player != null) {
                SynthPlayer.openMenu(player);
            }
            return true;
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void drawIcon(Minecraft mc, Gui gui, int x, int y) {
            NBTTagCompound look = Bodies.look(entity);
            String variant = look == null ? "vision" : SynthPlayer.variant(look).name().toLowerCase(Locale.ROOT);
            icon(mc, texture("synth_face_" + variant), x, y);
        }
    }

    /** The beam, held: lit as the key goes down, out as it comes up. */
    public static class Beam extends AbilityHeld {
        public Beam(EntityLivingBase entity) {
            super(entity);
        }

        @Override
        public void firstTick() {
            EntityPlayerMP player = server(entity);
            if (player != null) {
                SynthPlayer.fire(player);
            }
        }

        @Override
        public void updateTick() {
        }

        @Override
        public void lastTick() {
            EntityPlayerMP player = server(entity);
            if (player != null) {
                SynthPlayer.release(player);
            }
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void drawIcon(Minecraft mc, Gui gui, int x, int y) {
            icon(mc, texture("synth_beam"), x, y);
        }
    }

    /** A toggle whose "on" is the body's own state, not the ability's: pressing asks the body, and it shows what it is. */
    public abstract static class StateToggle extends AbilityToggle {
        private final String icon;

        protected StateToggle(EntityLivingBase entity, String icon) {
            super(entity);
            this.icon = icon;
        }

        /** Whether the body is in this state now (server). */
        protected abstract boolean on(EntityPlayerMP player);

        /** Into the state, or out of it (server). */
        protected abstract void flip(EntityPlayerMP player);

        @Override
        public boolean action() {
            EntityPlayerMP player = server(entity);
            if (player != null) {
                flip(player);
                setEnabled(on(player));
            }
            return true;
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            EntityPlayerMP player = server(entity);
            if (player != null && isEnabled() != on(player)) {
                setEnabled(on(player));
            }
        }

        @Override
        public void updateTick() {
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void drawIcon(Minecraft mc, Gui gui, int x, int y) {
            icon(mc, texture(icon), x, y);
        }
    }

    public static class Projection extends StateToggle {
        public Projection(EntityLivingBase entity) {
            super(entity, "synth_projection");
        }

        @Override
        protected boolean on(EntityPlayerMP player) {
            NBTTagCompound look = Bodies.look(player);
            return look != null && look.getBoolean(SynthPlayer.PROJECTING);
        }

        @Override
        protected void flip(EntityPlayerMP player) {
            SynthPlayer.toggleProjection(player);
        }
    }

    public static class Phase extends StateToggle {
        public Phase(EntityLivingBase entity) {
            super(entity, "synth_phase");
        }

        @Override
        protected boolean on(EntityPlayerMP player) {
            return SynthDensity.mode(player) == SynthDensity.Mode.PHASED;
        }

        @Override
        protected void flip(EntityPlayerMP player) {
            SynthDensity.toggle(player, SynthDensity.Mode.PHASED);
        }
    }

    public static class Density extends StateToggle {
        public Density(EntityLivingBase entity) {
            super(entity, "synth_density");
        }

        @Override
        protected boolean on(EntityPlayerMP player) {
            return SynthDensity.mode(player) == SynthDensity.Mode.DENSE;
        }

        @Override
        protected void flip(EntityPlayerMP player) {
            SynthDensity.toggle(player, SynthDensity.Mode.DENSE);
        }
    }

    /** Hero flight; cut while the power fails, slowed while dense, and taking off drops the projection. */
    public static class Flight extends AbilityFlight {
        public Flight(EntityLivingBase entity) {
            super(entity);
        }

        @Override
        public boolean action() {
            if (!isEnabled() && entity.getTags().contains(SynthEnergy.OFFLINE_TAG)) {
                return false;
            }
            return super.action();
        }

        @Override
        public void updateTick() {
            if (entity instanceof EntityPlayerMP && entity.getTags().contains(SynthEnergy.OFFLINE_TAG)) {
                setEnabled(false);
                return;
            }
            super.updateTick();
            if (SynthDensity.dense(entity)) {
                entity.motionX *= 0.4D;
                entity.motionZ *= 0.4D;
                if (entity.motionY > 0D) {
                    entity.motionY *= 0.4D;
                }
            }
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void drawIcon(Minecraft mc, Gui gui, int x, int y) {
            icon(mc, texture("synth_flight"), x, y);
        }
    }

    /** The vibranium body: always on, nothing to press ({@code entity.SynthArmor} turns the blows). */
    public static class Vibranium extends AbilityConstant {
        public Vibranium(EntityLivingBase entity) {
            super(entity);
        }

        @Override
        public void updateTick() {
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void drawIcon(Minecraft mc, Gui gui, int x, int y) {
            icon(mc, texture("synth_vibranium"), x, y);
        }
    }

    /** The Link Glasses' one power: the link to every synthezoid that answers to you. */
    public static class Link extends AbilityAction {
        public Link(EntityLivingBase entity) {
            super(entity);
        }

        @Override
        public boolean action() {
            EntityPlayerMP player = server(entity);
            if (player != null) {
                SynthLink.open(player, -1);
            }
            return true;
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void drawIcon(Minecraft mc, Gui gui, int x, int y) {
            icon(mc, texture("synth_link"), x, y);
        }
    }
}
