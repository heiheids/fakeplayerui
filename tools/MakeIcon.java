import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * 生成模组图标：假人（白色人形）+ 鼠标指针（表示图形化控制）。
 * 用法: java tools/MakeIcon.java <输出png路径>
 */
public class MakeIcon {

    public static void main(String[] args) throws Exception {
        int size = 128;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.scale(2.0, 2.0); // 以下按 64x64 设计坐标绘制

        // 圆角深色底
        g.setColor(new Color(0x2B, 0x2B, 0x35, 0xFF));
        g.fillRoundRect(2, 2, 60, 60, 14, 14);

        // 人形（假人）：头 + 身体
        g.setColor(new Color(0xE8, 0xE8, 0xE8));
        g.fillOval(20, 10, 14, 14);                    // 头
        g.fillRoundRect(17, 26, 20, 22, 6, 6);         // 身体

        // 鼠标指针（右下角，黑色描边白色填充）
        int[][] cursor = {{38, 34}, {38, 56}, {44, 50}, {48, 60}, {52, 58}, {48, 48}, {56, 48}};
        g.setColor(Color.BLACK);
        drawThickPolygon(g, cursor, 5);
        g.setColor(Color.WHITE);
        drawThickPolygon(g, cursor, 3);

        g.dispose();
        File out = new File(args.length > 0 ? args[0] : "icon.png");
        ImageIO.write(img, "PNG", out);
        System.out.println("icon written: " + out.getAbsolutePath());
    }

    private static void drawThickPolygon(Graphics2D g, int[][] pts, int width) {
        java.awt.Polygon p = new java.awt.Polygon();
        for (int[] pt : pts) {
            p.addPoint(pt[0], pt[1]);
        }
        Stroke old = g.getStroke();
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawPolygon(p);
        g.setStroke(old);
        g.fillPolygon(p);
    }
}