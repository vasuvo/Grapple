package io.terslenk.grapple;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Display.Brightness;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class HookManager {
   private final GrapplePlugin plugin;
   double arrowSpeed;
   double maxRange;
   int cooldownTicks;
   private double minRope;
   private double maxSpeed;
   private double attachBoost;
   private double pullSpeed;
   private double gravity;
   private double steerForce;
   private double spring;
   private double drag;
   private BlockData ropeBlock;
   private int segments;
   private float thickness;
   private float halfThick;
   private boolean showHud;
   private final Map<UUID, HookManager.HookState> active = new HashMap<>();

   public HookManager(GrapplePlugin plugin) {
      this.plugin = plugin;
      this.loadConfig();
   }

   public void loadConfig() {
      FileConfiguration cfg = this.plugin.getConfig();
      this.arrowSpeed = cfg.getDouble("arrow-speed", 4.0);
      this.maxRange = cfg.getDouble("max-range", 56.0);
      this.minRope = cfg.getDouble("min-rope", 2.5);
      this.maxSpeed = cfg.getDouble("max-speed", 1.35);
      this.cooldownTicks = cfg.getInt("cooldown-ticks", 10);
      this.attachBoost = cfg.getDouble("physics.attach-boost", 0.45);
      this.pullSpeed = cfg.getDouble("physics.pull-speed", 0.065);
      this.gravity = cfg.getDouble("physics.gravity", 0.055);
      this.steerForce = cfg.getDouble("physics.steer-force", 0.025);
      this.spring = cfg.getDouble("physics.spring", 0.18);
      this.drag = cfg.getDouble("physics.drag", 0.975);
      String matName = cfg.getString("visuals.rope-material", "STRIPPED_ACACIA_WOOD");
      Material mat = Material.matchMaterial(matName);
      if (mat == null || !mat.isBlock()) {
         mat = Material.STRIPPED_ACACIA_WOOD;
      }

      this.ropeBlock = mat.createBlockData();
      this.segments = Math.clamp((long)cfg.getInt("visuals.segments", 14), 2, 40);
      this.thickness = (float)cfg.getDouble("visuals.thickness", 0.07);
      this.halfThick = this.thickness * 0.5F;
      this.showHud = cfg.getBoolean("visuals.show-hud", true);
   }

   public boolean isHooked(Player p) {
      return this.active.containsKey(p.getUniqueId());
   }

   public void reel(Player p) {
      HookManager.HookState s = this.active.get(p.getUniqueId());
      if (s != null) {
         s.reelTicks = 6;
      }
   }

   public void attach(Player p, Vector anchor) {
      this.release(p);
      Vector pos = p.getBoundingBox().getCenter();
      double dist = pos.distance(anchor);
      if (!(dist > this.maxRange) && !(dist < 1.0)) {
         List<BlockDisplay> list = new ArrayList<>(this.segments);
         Location loc = p.getLocation();

         for (int i = 0; i < this.segments; i++) {
            BlockDisplay bd = (BlockDisplay)p.getWorld().spawn(loc, BlockDisplay.class, d -> {
               d.setBlock(this.ropeBlock);
               d.setBrightness(new Brightness(15, 15));
               d.setPersistent(false);
               d.setTeleportDuration(1);
               d.setInterpolationDuration(1);
               d.setViewRange(2.0F);
               d.setDisplayWidth((float)this.maxRange * 2.0F);
               d.setDisplayHeight((float)this.maxRange * 2.0F);
            });
            list.add(bd);
         }

         Vector dir = anchor.clone().subtract(pos).normalize();
         Vector startVel = p.getVelocity().clone().multiply(0.6).add(dir.multiply(this.attachBoost)).add(new Vector(0.0, 0.12, 0.0));
         this.clampSpeed(startVel);
         p.setVelocity(startVel);
         Location anchorLoc = anchor.toLocation(p.getWorld());
         p.getWorld().spawnParticle(Particle.CLOUD, anchorLoc, 12, 0.15, 0.15, 0.15, 0.05);
         p.getWorld().playSound(anchorLoc, Sound.BLOCK_CHAIN_PLACE, 1.2F, 0.8F);
         p.playSound(loc, Sound.ENTITY_ARROW_HIT_PLAYER, 0.6F, 1.4F);
         double startLen = Math.max(this.minRope, dist * 0.95);
         HookManager.HookState state = new HookManager.HookState(anchor.clone(), startLen, pos, startVel, list);
         this.active.put(p.getUniqueId(), state);
         this.renderRope(p, pos, state);
      }
   }

   public void release(Player p) {
      HookManager.HookState s = this.active.remove(p.getUniqueId());
      if (s != null) {
         s.displays.forEach(Entity::remove);
         if (this.showHud) {
            p.sendActionBar(Component.empty());
         }

         Vector v = p.getVelocity();
         if (v.lengthSquared() > 0.25) {
            p.setVelocity(v.add(new Vector(0.0, 0.12, 0.0)));
         }

         p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, 0.5F, 1.6F);
      }
   }

   public void releaseAll() {
      this.active.values().forEach(s -> s.displays.forEach(Entity::remove));
      this.active.clear();
   }

   public void tickAll() {
      Iterator<Entry<UUID, HookManager.HookState>> it = this.active.entrySet().iterator();

      while (it.hasNext()) {
         Entry<UUID, HookManager.HookState> entry = it.next();
         Player p = Bukkit.getPlayer(entry.getKey());
         HookManager.HookState s = entry.getValue();
         boolean valid = p != null
            && p.isOnline()
            && !p.isDead()
            && p.getGameMode() != GameMode.SPECTATOR
            && p.getWorld().equals(s.displays.getFirst().getWorld())
            && this.tickPlayer(p, s);
         if (!valid) {
            s.displays.forEach(Entity::remove);
            if (p != null && this.showHud) {
               p.sendActionBar(Component.empty());
            }

            it.remove();
         }
      }
   }

   private boolean tickPlayer(Player p, HookManager.HookState s) {
      Vector pos = p.getBoundingBox().getCenter();
      Vector clientVel = pos.clone().subtract(s.lastPos);
      s.lastPos = pos.clone();
      Vector toAnchor = s.anchor.clone().subtract(pos);
      double dist = toAnchor.length();
      if (dist < 1.8) {
         return false;
      } else {
         Vector dir = toAnchor.clone().multiply(1.0 / dist);
         s.ticks++;
         Vector vel = s.vel.clone().multiply(0.5).add(clientVel.multiply(0.5));
         vel.setY(vel.getY() - this.gravity);
         Vector look = p.getEyeLocation().getDirection();
         double dot = look.dot(dir);
         if (dist > 5.0 && dot < 0.95) {
            Vector tangent = look.clone().subtract(dir.clone().multiply(dot));
            if (tangent.lengthSquared() > 1.0E-4) {
               double scale = Math.min(1.0, (dist - 5.0) / 15.0);
               vel.add(tangent.normalize().multiply(this.steerForce * scale));
            }
         }

         boolean reeling = s.reelTicks > 0;
         if (reeling) {
            s.reelTicks--;
            s.length = Math.max(this.minRope, dist - 0.45);
            vel.add(dir.clone().multiply(this.pullSpeed));
            Vector radial = dir.clone().multiply(vel.dot(dir));
            Vector side = vel.clone().subtract(radial);
            vel.subtract(side.multiply(0.18));
            if (s.ticks % 2 == 0) {
               p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_DISPENSE, 0.2F, 1.8F);
            }
         } else if (dist < s.length - 1.5 && vel.getY() > 0.05) {
            s.length = Math.max(this.minRope, s.length * 0.98 + dist * 0.02);
         }

         if (dist > s.length) {
            double stretch = dist - s.length;
            double radialVel = vel.dot(dir);
            if (radialVel < 0.0) {
               vel.subtract(dir.clone().multiply(radialVel * 0.85));
            }

            vel.add(dir.clone().multiply(Math.min(0.28, stretch * this.spring)));
         }

         if (dist < 6.0) {
            Vector radial = dir.clone().multiply(vel.dot(dir));
            Vector side = vel.clone().subtract(radial);
            vel.subtract(side.multiply(0.15));
         }

         vel.multiply(this.drag);
         this.clampSpeed(vel);
         s.vel = vel.clone();
         p.setVelocity(vel);
         p.setFallDistance(0.0F);
         if (vel.lengthSquared() > 0.55 && s.ticks % 2 == 0) {
            p.getWorld().spawnParticle(Particle.CLOUD, pos.toLocation(p.getWorld()), 1, 0.2, 0.2, 0.2, 0.01);
         }

         if (this.showHud) {
            this.updateHud(p, dist, vel.length(), reeling, dist > s.length);
         }

         this.renderRope(p, pos, s);
         return true;
      }
   }

   private void updateHud(Player p, double dist, double speed, boolean reeling, boolean swinging) {
      Component state;
      if (reeling) {
         state = Component.text("REELING", NamedTextColor.GOLD);
      } else if (swinging) {
         state = Component.text("SWINGING", NamedTextColor.AQUA);
      } else {
         state = Component.text("LOOSE", NamedTextColor.GRAY);
      }

      int bars = 8;
      int filled = (int)Math.round(Math.min(1.0, speed / this.maxSpeed) * bars);
      NamedTextColor color = filled >= 7 ? NamedTextColor.RED : (filled >= 4 ? NamedTextColor.YELLOW : NamedTextColor.GREEN);
      Component bar = Component.text("■".repeat(Math.max(0, filled)), color)
         .append(Component.text("■".repeat(Math.max(0, bars - filled)), NamedTextColor.DARK_GRAY));
      Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
      p.sendActionBar(
         state.append(sep)
            .append(bar)
            .append(Component.text(String.format(Locale.ROOT, " %.1f m/s", speed * 20.0), NamedTextColor.WHITE))
            .append(sep)
            .append(Component.text(String.format(Locale.ROOT, "%.1fm", dist), NamedTextColor.GRAY))
      );
   }

   private void renderRope(Player p, Vector center, HookManager.HookState s) {
      Vector look = p.getEyeLocation().getDirection();
      Vector right = look.clone().crossProduct(new Vector(0, 1, 0));
      if (right.lengthSquared() < 1.0E-4) {
         right = new Vector(1, 0, 0);
      } else {
         right.normalize();
      }

      Vector start = center.clone().add(right.clone().multiply(0.38)).add(new Vector(0.0, 0.15, 0.0));
      Vector diff = s.anchor.clone().subtract(start);
      double total = diff.length();
      if (!(total < 0.001)) {
         Vector mid = start.clone().add(diff.multiply(0.5));
         double whip = Math.sin(s.ticks * 1.1) * Math.exp(-s.ticks * 0.22) * Math.min(3.0, total * 0.14);
         Vector offset = s.vel.clone().multiply(-1.1).add(right.multiply(whip));
         if (s.reelTicks > 0) {
            offset.multiply(0.25);
         }

         Vector ctrl = mid.add(offset);
         Vector prev = start;
         int n = s.displays.size();

         for (int i = 0; i < n; i++) {
            double t = (double)(i + 1) / n;
            double inv = 1.0 - t;
            Vector next = start.clone().multiply(inv * inv).add(ctrl.clone().multiply(2.0 * inv * t)).add(s.anchor.clone().multiply(t * t));
            Vector seg = next.clone().subtract(prev);
            double len = seg.length();
            BlockDisplay bd = s.displays.get(i);
            if (len > 1.0E-4) {
               Vector3f dir = new Vector3f((float)(seg.getX() / len), (float)(seg.getY() / len), (float)(seg.getZ() / len));
               Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0.0F, 0.0F, 1.0F), dir);
               Vector3f shift = new Vector3f(-this.halfThick, -this.halfThick, 0.0F).rotate(rot);
               bd.setTransformation(new Transformation(shift, rot, new Vector3f(this.thickness, this.thickness, (float)len + 0.04F), new Quaternionf()));
               bd.setInterpolationDelay(0);
               bd.teleport(prev.toLocation(bd.getWorld()));
            }

            prev = next;
         }
      }
   }

   private void clampSpeed(Vector v) {
      double sq = v.lengthSquared();
      if (sq > this.maxSpeed * this.maxSpeed) {
         v.multiply(this.maxSpeed / Math.sqrt(sq));
      }
   }

   private static final class HookState {
      final Vector anchor;
      final List<BlockDisplay> displays;
      double length;
      Vector vel;
      Vector lastPos;
      int ticks;
      int reelTicks;

      HookState(Vector anchor, double length, Vector pos, Vector vel, List<BlockDisplay> displays) {
         this.anchor = anchor;
         this.length = length;
         this.lastPos = pos.clone();
         this.vel = vel.clone();
         this.displays = displays;
      }
   }
}
