package me.aurelia.cf;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;

public class AureliaCF extends JavaPlugin implements CommandExecutor, TabCompleter {

    public final MiniMessage mm = MiniMessage.miniMessage();
    public final Map<UUID, Bet> bets = Collections.synchronizedMap(new LinkedHashMap<>());

    /** Thread-safe kopya (Folia icin). */
    public List<Bet> betList() {
        synchronized (bets) { return new ArrayList<>(bets.values()); }
    }
    private Economy eco;
    private File dataFile;
    private FileConfiguration data;
    private CFGui gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            getLogger().severe("Vault ekonomi plugini bulunamadi! Plugin kapatiliyor.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        eco = rsp.getProvider();
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        gui = new CFGui(this);
        getServer().getPluginManager().registerEvents(gui, this);
        getCommand("cf").setExecutor(this);
        getCommand("cf").setTabCompleter(this);
    }

    @Override
    public void onDisable() {
        if (gui != null) gui.finishAllSpins();
        // acik bahisleri iade et
        for (Bet b : betList()) {
            eco.depositPlayer(Bukkit.getOfflinePlayer(b.owner), b.amount);
        }
        bets.clear();
        saveData();
    }

    // ---------- Komut ----------
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 1 && a[0].equalsIgnoreCase("reload")) {
            if (!s.hasPermission("aureliacf.admin")) { s.sendMessage(msg("no-permission")); return true; }
            reloadConfig();
            s.sendMessage(msg("reload"));
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage(msg("only-player")); return true; }
        if (!p.hasPermission("aureliacf.use")) { p.sendMessage(msg("no-permission")); return true; }
        if (a.length == 0) { gui.openMain(p); return true; }
        if (a.length == 2) {
            double amount = parseAmount(a[0]);
            String side = a[1].equalsIgnoreCase("yazi") || a[1].equalsIgnoreCase("yazı") ? "YAZI"
                    : a[1].equalsIgnoreCase("tura") ? "TURA" : null;
            if (amount <= 0 || side == null) { p.sendMessage(msg("usage")); return true; }
            createBet(p, amount, side);
            return true;
        }
        p.sendMessage(msg("usage"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 2) return List.of("yazi", "tura");
        return List.of();
    }

    // ---------- Bahis ----------
    public boolean createBet(Player p, double amount, String side) {
        double min = getConfig().getDouble("settings.min-bet", 1000);
        int max = getConfig().getInt("settings.max-open-bets-per-player", 5);
        if (amount < min) { p.sendMessage(msg("min-bet", "{min}", fmt(min))); return false; }
        long open = betList().stream().filter(b -> b.owner.equals(p.getUniqueId())).count();
        if (open >= max) { p.sendMessage(msg("too-many-bets", "{max}", String.valueOf(max))); return false; }
        if (!eco.has(p, amount)) { p.sendMessage(msg("not-enough-money", "{amount}", fmt(amount))); return false; }
        if (!eco.withdrawPlayer(p, amount).transactionSuccess()) {
            p.sendMessage(msg("not-enough-money", "{amount}", fmt(amount)));
            return false;
        }
        Bet bet = new Bet(p.getUniqueId(), p.getName(), amount, side);
        bets.put(bet.id, bet);
        p.sendMessage(msg("bet-created", "{amount}", fmt(amount), "{side}", sideName(side)));
        if (getConfig().getBoolean("settings.broadcast-create", true)) {
            Component bc = msg("bet-broadcast", "{player}", p.getName(), "{amount}", fmt(amount), "{side}", sideName(side));
            Bukkit.getGlobalRegionScheduler().run(this, t -> Bukkit.broadcast(bc));
        }
        return true;
    }

    public void cancelBet(Player p, Bet b) {
        if (bets.remove(b.id) == null) { p.sendMessage(msg("bet-gone")); return; }
        eco.depositPlayer(p, b.amount);
        p.sendMessage(msg("bet-cancelled"));
    }

    // ---------- Ekonomi ----------
    public Economy eco() { return eco; }

    // ---------- Istatistik ----------
    public synchronized void recordResult(OfflinePlayer winner, OfflinePlayer loser, double profit) {
        String w = "stats." + winner.getUniqueId();
        data.set(w + ".name", winner.getName());
        data.set(w + ".wins", data.getInt(w + ".wins") + 1);
        data.set(w + ".won", data.getDouble(w + ".won") + profit);
        String l = "stats." + loser.getUniqueId();
        data.set(l + ".name", loser.getName());
        data.set(l + ".losses", data.getInt(l + ".losses") + 1);
        saveData();
    }

    public synchronized List<UUID> top(int n) {
        ConfigurationSection sec = data.getConfigurationSection("stats");
        if (sec == null) return List.of();
        List<String> keys = new ArrayList<>(sec.getKeys(false));
        keys.removeIf(k -> sec.getDouble(k + ".won") <= 0);
        keys.sort((x, y) -> Double.compare(sec.getDouble(y + ".won"), sec.getDouble(x + ".won")));
        List<UUID> out = new ArrayList<>();
        for (String k : keys) { if (out.size() >= n) break; out.add(UUID.fromString(k)); }
        return out;
    }

    public synchronized String statName(UUID u) { return data.getString("stats." + u + ".name", "?"); }
    public synchronized int statWins(UUID u) { return data.getInt("stats." + u + ".wins"); }
    public synchronized int statLosses(UUID u) { return data.getInt("stats." + u + ".losses"); }
    public synchronized double statWon(UUID u) { return data.getDouble("stats." + u + ".won"); }

    private synchronized void saveData() {
        try { data.save(dataFile); } catch (IOException e) { getLogger().warning("data.yml kaydedilemedi: " + e.getMessage()); }
    }

    // ---------- Yardimcilar ----------
    public Component msg(String key, String... kv) {
        String s = getConfig().getString("messages." + key, "<red>Eksik mesaj: " + key);
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace(kv[i], kv[i + 1]);
        return mm.deserialize(getConfig().getString("messages.prefix", "") + s);
    }

    public String fmt(double v) {
        DecimalFormat df = new DecimalFormat(getConfig().getString("settings.money-format", "#,##0.##"),
                DecimalFormatSymbols.getInstance(Locale.US));
        return df.format(v);
    }

    public String sideName(String key) { return getConfig().getString("sides." + key, key); }

    /** 500, 500k, 2m, 1.5b, 3t destekler. Gecersizse -1 doner. */
    public double parseAmount(String in) {
        String s = in.toLowerCase(Locale.ROOT).replace(",", "").replace("_", "").trim();
        if (s.isEmpty()) return -1;
        double mult = 1;
        char last = s.charAt(s.length() - 1);
        switch (last) {
            case 'k' -> mult = 1_000d;
            case 'm' -> mult = 1_000_000d;
            case 'b' -> mult = 1_000_000_000d;
            case 't' -> mult = 1_000_000_000_000d;
        }
        if (mult != 1) s = s.substring(0, s.length() - 1);
        try {
            double v = Double.parseDouble(s) * mult;
            if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0) return -1;
            return v;
        } catch (NumberFormatException e) { return -1; }
    }
}
