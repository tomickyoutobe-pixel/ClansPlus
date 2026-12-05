package dev.clans;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/** Оформление названия клана: цвет / градиент (2-3 цвета) / жирный, курсив, подчёркнутый, зачёркнутый. */
public class NameStyle {

    public String solid = "#FFFFFF";
    public boolean gradient = false;
    /** Цвета градиента. Третий (index 2) необязателен и может быть null. */
    public String[] grad = {"#FF5555", "#5555FF", null};
    public boolean bold, italic, underlined, strikethrough;

    public NameStyle copy() {
        NameStyle n = new NameStyle();
        n.solid = solid;
        n.gradient = gradient;
        n.grad = grad.clone();
        n.bold = bold;
        n.italic = italic;
        n.underlined = underlined;
        n.strikethrough = strikethrough;
        return n;
    }

    /** Строка в формате MiniMessage. Название уже проверено на допустимые символы. */
    public String mini(String plain) {
        StringBuilder sb = new StringBuilder();
        if (gradient) {
            List<String> cs = new ArrayList<>();
            for (String g : grad) if (g != null) cs.add(g);
            if (cs.size() < 2) cs.add("#FFFFFF");
            sb.append("<gradient:").append(String.join(":", cs)).append(">");
        } else {
            sb.append("<").append(solid).append(">");
        }
        if (bold) sb.append("<bold>");
        if (italic) sb.append("<italic>");
        if (underlined) sb.append("<underlined>");
        if (strikethrough) sb.append("<strikethrough>");
        sb.append(plain);
        return sb.toString();
    }

    public void save(ConfigurationSection s) {
        s.set("solid", solid);
        s.set("gradient", gradient);
        s.set("g1", grad[0]);
        s.set("g2", grad[1]);
        s.set("g3", grad[2]);
        s.set("bold", bold);
        s.set("italic", italic);
        s.set("underlined", underlined);
        s.set("strikethrough", strikethrough);
    }

    public static NameStyle load(ConfigurationSection s) {
        NameStyle n = new NameStyle();
        if (s == null) return n;
        n.solid = s.getString("solid", "#FFFFFF");
        n.gradient = s.getBoolean("gradient");
        n.grad[0] = s.getString("g1", "#FF5555");
        n.grad[1] = s.getString("g2", "#5555FF");
        n.grad[2] = s.getString("g3");
        n.bold = s.getBoolean("bold");
        n.italic = s.getBoolean("italic");
        n.underlined = s.getBoolean("underlined");
        n.strikethrough = s.getBoolean("strikethrough");
        return n;
    }
}
