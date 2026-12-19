package me.aurelia.cf;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public class CFGui implements Listener {

    private final AureliaCF pl;
    private final MiniMessage mm;
    private final Map<UUID, String> pending = new ConcurrentHashMap<>();
    private final Set<Spin> spins = ConcurrentHashMap.newKeySet();

    enum Type { MAIN, SIDE, LIST, TOP, HOWTO, SPIN }

    static class Holder implements InventoryHolder {
        final Type type;
        final Map<Integer, UUID> bets = new HashMap<>();
        Inventory inv;
        Holder(Type t) { type = t; }
        @Override public Inventory getInventory() { return inv; }
    }

    public CFGui(AureliaCF pl) {
        this.pl = pl;
        this.mm = pl.mm;
    }

    // ---------- Yardimcilar ----------
    private String grad(String t) { return "<gradient:#FFD700:#FF8C00><bold>" + t + "</bold></gradient>"; }

    private Component c(String s) { return mm.deserialize(s).decoration(TextDecoration.ITALIC, false); }

    private Holder make(Type t, int size, String titleKey) {
        Holder h = new Holder(t);
        h.inv = Bukkit.createInventory(h, size, mm.deserialize(pl.getConfig().getString("gui.titles." + titleKey, "CF")));
        return h;
    }

    private ItemStack item(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta im = it.getItemMeta();
        im.displayName(c(SmallCaps.convert(name)));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(c(s));
            im.lore(l);
        }
        it.setItemMeta(im);
        return it;
    }

    private ItemStack head(OfflinePlayer op, String name, String... lore) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) it.getItemMeta();
        sm.setOwningPlayer(op);
        sm.displayName(c(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(c(s));
        sm.lore(l);
        it.setItemMeta(sm);
        return it;
    }

    /** Bos slotlari doldurur: ust/alt satir turuncu, ortasi sari (satranc deseni yok). */
    private void fill(Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) {
                int rows = inv.getSize() / 9, row = i / 9;
                boolean edge = row == 0 || row == rows - 1;
                inv.setItem(i, item(edge ? Material.ORANGE_STAINED_GLASS_PANE : Material.YELLOW_STAINED_GLASS_PANE, " "));
            }
        }
    }

    // ---------- Menuler ----------
    public void openMain(Player p) {
        Holder h = make(Type.MAIN, 54, "main");
        UUID u = p.getUniqueId();

        // Orta satir: ortada Bahis Olustur, yanlarda Aktif Bahisler ve En Cok Kazananlar
        h.inv.setItem(20, item(Material.CHEST, grad("Aktif Bahisler"),
                "<gray>Açık bahislere katıl.", "",
                "<gray>Şu an: <gold>" + pl.bets.size() + " <gray>bahis", "", "<yellow>▶ Tıkla"));
        h.inv.setItem(22, item(Material.GOLD_INGOT, grad("Bahis Oluştur"),
                "<gray>Yazı ya da Tura seç,", "<gray>istediğin kadar para yatır.", "",
                "<yellow>▶ Tıkla"));
        h.inv.setItem(24, item(Material.NETHER_STAR, grad("En Çok Kazananlar"),
                "<gray>Sunucunun en şanslıları.", "", "<yellow>▶ Tıkla"));

        // Alt satir: istatistik, nasil oynanir, kapat
        h.inv.setItem(46, head(p, grad(SmallCaps.convert("İstatistiklerin")),
                "<gray>Galibiyet: <green>" + pl.statWins(u),
                "<gray>Mağlubiyet: <red>" + pl.statLosses(u),
                "<gray>Toplam kazanç: <yellow>" + pl.fmt(pl.statWon(u))));
        h.inv.setItem(49, item(Material.BOOK, grad("Nasıl Oynanır?"),
                "<gray>Kuralları öğren.", "", "<yellow>▶ Tıkla"));
        h.inv.setItem(52, item(Material.BARRIER, "<red><bold>Kapat"));

        fillMain(h.inv);
        p.openInventory(h.inv);
    }

    /** Ana menu icin sari-turuncu gradient arka plan. Ust ve alt kenar turuncu, orta sari. */
    private void fillMain(Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) != null) continue;
            int row = i / 9, col = i % 9;
            boolean orange = row == 0 || row == 5 || (row == 2 && (col <= 1 || col >= 7));
            inv.setItem(i, item(orange ? Material.ORANGE_STAINED_GLASS_PANE : Material.YELLOW_STAINED_GLASS_PANE, " "));
        }
    }

    public void openSide(Player p) {
        Holder h = make(Type.SIDE, 27, "side");
        h.inv.setItem(11, item(Material.GOLD_NUGGET, grad(pl.sideName("YAZI")), "<gray>Bu tarafı seç.", "", "<yellow>▶ Tıkla"));
        h.inv.setItem(15, item(Material.COPPER_INGOT, grad(pl.sideName("TURA")), "<gray>Bu tarafı seç.", "", "<yellow>▶ Tıkla"));
        h.inv.setItem(22, item(Material.ARROW, "<yellow>◀ Geri"));
        fill(h.inv);
        p.openInventory(h.inv);
    }

    public void openList(Player p) {
        Holder h = make(Type.LIST, 54, "list");
        int i = 0;
        for (Bet b : pl.betList()) {
            if (i >= 45) break;
            boolean own = b.owner.equals(p.getUniqueId());
            h.inv.setItem(i, head(Bukkit.getOfflinePlayer(b.owner), "<gold><bold>" + b.ownerName,
                    "<gray>Miktar: <yellow>" + pl.fmt(b.amount),
                    "<gray>Onun tarafı: <gold>" + pl.sideName(b.side),
                    "<gray>Senin tarafın: <gold>" + pl.sideName(b.otherSide()),
                    "",
                    own ? "<red>▶ Senin bahsin - iptal için tıkla" : "<yellow>▶ Katılmak için tıkla"));
            h.bets.put(i, b.id);
            i++;
        }
        h.inv.setItem(49, item(Material.ARROW, "<yellow>◀ Geri"));
        fill(h.inv);
        p.openInventory(h.inv);
    }

    public void openTop(Player p) {
        Holder h = make(Type.TOP, 36, "top");
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21};
        List<UUID> top = pl.top(10);
        for (int i = 0; i < top.size(); i++) {
            UUID u = top.get(i);
            h.inv.setItem(slots[i], head(Bukkit.getOfflinePlayer(u), "<gradient:#FFD700:#FF8C00><bold>#" + (i + 1) + " " + pl.statName(u),
                    "<gray>Toplam kazanç: <yellow>" + pl.fmt(pl.statWon(u)),
                    "<gray>Galibiyet: <green>" + pl.statWins(u),
                    "<gray>Mağlubiyet: <red>" + pl.statLosses(u)));
        }
        h.inv.setItem(31, item(Material.ARROW, "<yellow>◀ Geri"));
        fill(h.inv);
        p.openInventory(h.inv);
    }

    public void openHowto(Player p) {
        Holder h = make(Type.HOWTO, 27, "howto");
        List<String> lines = pl.getConfig().getStringList("gui.howto");
        h.inv.setItem(13, item(Material.BOOK, grad("Nasıl Oynanır?"), lines.toArray(new String[0])));
        h.inv.setItem(22, item(Material.ARROW, "<yellow>◀ Geri"));
        fill(h.inv);
        p.openInventory(h.inv);
    }

    // ---------- Tiklamalar ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int s = e.getSlot();
        switch (h.type) {
            case MAIN -> {
                if (s == 22) openSide(p);
                else if (s == 20) openList(p);
                else if (s == 24) openTop(p);
                else if (s == 49) openHowto(p);
                else if (s == 52) p.closeInventory();
            }
            case SIDE -> {
                if (s == 11) startInput(p, "YAZI");
                else if (s == 15) startInput(p, "TURA");
                else if (s == 22) openMain(p);
            }
            case LIST -> {
                if (s == 49) { openMain(p); return; }
                UUID id = h.bets.get(s);
                if (id == null) return;
                Bet b = pl.bets.get(id);
                if (b == null) { p.sendMessage(pl.msg("bet-gone")); openList(p); return; }
                if (b.owner.equals(p.getUniqueId())) { pl.cancelBet(p, b); openList(p); }
                else join(p, b);
            }
            case TOP -> { if (s == 31) openMain(p); }
            case HOWTO -> { if (s == 22) openMain(p); }
            default -> { }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    // ---------- Sohbetten miktar alma ----------
    private void startInput(Player p, String side) {
        p.closeInventory();
        pending.put(p.getUniqueId(), side);
        p.sendMessage(pl.msg("input-prompt", "{side}", pl.sideName(side)));
    }

    @EventHandler
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        String side = pending.get(p.getUniqueId());
        if (side == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        // Folia: oyuncunun kendi bolge thread'inde calistir
        p.getScheduler().run(pl, task -> {
            pending.remove(p.getUniqueId());
            if (text.equalsIgnoreCase("iptal") || text.equalsIgnoreCase("cancel")) {
                p.sendMessage(pl.msg("input-cancelled"));
                openMain(p);
                return;
            }
            double amount = pl.parseAmount(text);
            if (amount <= 0) { p.sendMessage(pl.msg("invalid-amount")); openMain(p); return; }
            pl.createBet(p, amount, side);
            openMain(p);
        }, null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { pending.remove(e.getPlayer().getUniqueId()); }

    // ---------- Katilma ve cark ----------
    private void join(Player p, Bet b) {
        if (!pl.eco().has(p, b.amount)) {
            p.sendMessage(pl.msg("not-enough-money", "{amount}", pl.fmt(b.amount)));
            return;
        }
        if (pl.bets.remove(b.id) == null) { p.sendMessage(pl.msg("bet-gone")); openList(p); return; }
        if (!pl.eco().withdrawPlayer(p, b.amount).transactionSuccess()) {
            pl.bets.put(b.id, b);
            p.sendMessage(pl.msg("not-enough-money", "{amount}", pl.fmt(b.amount)));
            return;
        }
        Spin spin = new Spin(b, p);
        spins.add(spin);
        spin.start();
    }

    public void finishAllSpins() {
        for (Spin s : new ArrayList<>(spins)) s.finish(true);
    }

    /** Oyuncuyla ilgili islemleri (GUI, ses, mesaj) oyuncunun kendi thread'inde yapar. */
    private void onPlayer(OfflinePlayer op, Consumer<Player> action) {
        Player online = op.getPlayer();
        if (online == null) return;
        online.getScheduler().run(pl, t -> action.accept(online), null);
    }

    private class Spin implements Runnable {
        final Bet bet;
        final OfflinePlayer a; // bahsi acan
        final OfflinePlayer b; // katilan
        final boolean aWins;
        final int total;
        final Holder holder;
        int frame = 0;
        boolean done = false;

        Spin(Bet bet, Player joiner) {
            this.bet = bet;
            this.a = Bukkit.getOfflinePlayer(bet.owner);
            this.b = joiner;
            this.aWins = ThreadLocalRandom.current().nextBoolean(); // tamamen rastgele
            int f = 28 + ThreadLocalRandom.current().nextInt(10);
            if ((f % 2 == 0) != aWins) f++; // merkez slotta kazananin kafasi dursun
            this.total = f;
            this.holder = make(Type.SPIN, 27, "spin");
        }

        void start() {
            for (OfflinePlayer op : List.of(a, b)) onPlayer(op, pp -> pp.openInventory(holder.inv));
            render();
            schedule(10L);
        }

        private void schedule(long delay) {
            // Cark zamanlayicisi global thread'de; oyuncu islemleri onPlayer ile kendi thread'lerinde
            Bukkit.getGlobalRegionScheduler().runDelayed(pl, t -> run(), Math.max(1L, delay));
        }

        private ItemStack headFor(boolean first) {
            OfflinePlayer op = first ? a : b;
            String side = first ? bet.side : bet.otherSide();
            String color = first ? "<#FFD700>" : "<#FF8C00>";
            return head(op, color + "<bold>" + op.getName(),
                    "<gray>Taraf: <gold>" + pl.sideName(side),
                    "<gray>Bahis: <yellow>" + pl.fmt(bet.amount));
        }

        private synchronized void render() {
            Inventory inv = holder.inv;
            inv.clear();
            for (int j = 0; j < 9; j++) inv.setItem(9 + j, headFor((frame + j) % 2 == 0));
            inv.setItem(4, item(Material.HOPPER, grad("▼")));
            inv.setItem(22, item(Material.END_ROD, grad("▲")));
            fill(inv);
            float pitch = 0.8f + (frame / (float) total) * 1.2f;
            for (OfflinePlayer op : List.of(a, b)) {
                onPlayer(op, pp -> pp.playSound(pp.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, pitch));
            }
        }

        @Override
        public void run() {
            if (done) return;
            frame++;
            render();
            if (frame >= total) {
                for (OfflinePlayer op : List.of(a, b)) {
                    onPlayer(op, pp -> pp.playSound(pp.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f));
                }
                Bukkit.getGlobalRegionScheduler().runDelayed(pl, t -> finish(false), 40L);
            } else {
                schedule(1 + frame / 6);
            }
        }

        /** shutdown=true: sunucu kapanirken scheduler kullanmadan sadece parayi dagitir. */
        void finish(boolean shutdown) {
            synchronized (this) {
                if (done) return;
                done = true;
            }
            spins.remove(this);

            OfflinePlayer winner = aWins ? a : b;
            OfflinePlayer loser = aWins ? b : a;
            double pot = bet.amount * 2;
            double tax = pot * pl.getConfig().getDouble("settings.tax-percent", 0) / 100.0;
            double payout = pot - tax;
            pl.eco().depositPlayer(winner, payout);
            pl.recordResult(winner, loser, payout - bet.amount);
            if (shutdown) return;

            onPlayer(winner, pp -> pp.sendMessage(pl.msg("win", "{amount}", pl.fmt(payout))));
            onPlayer(loser, pp -> pp.sendMessage(pl.msg("lose", "{amount}", pl.fmt(bet.amount))));

            if (bet.amount * 2 >= pl.getConfig().getDouble("settings.broadcast-win-min", 1_000_000)) {
                Bukkit.broadcast(pl.msg("win-broadcast", "{winner}", String.valueOf(winner.getName()),
                        "{loser}", String.valueOf(loser.getName()), "{amount}", pl.fmt(payout)));
            }
            for (OfflinePlayer op : List.of(a, b)) {
                onPlayer(op, pp -> {
                    if (pp.getOpenInventory().getTopInventory().getHolder() == holder) pp.closeInventory();
                });
            }
        }
    }
}
