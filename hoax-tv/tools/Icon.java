import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Build-time vector master. The application only ships the small launcher PNG. */
public final class Icon {
    private static final int SIZE = 144, AA = 4;
    private static Color c(int argb) { return new Color(argb, true); }
    private static Ellipse2D.Float circle(float radius) {
        return new Ellipse2D.Float(72-radius,72-radius,2*radius,2*radius);
    }
    private static void glow(Graphics2D g, Shape shape, float x,float y,float radius,int rgb) {
        g.setPaint(new RadialGradientPaint(x,y,radius,new float[]{0f,1f},
                new Color[]{c(rgb),c(rgb&0xffffff)}));
        g.fill(shape);
    }
    public static void main(String[] args) throws Exception {
        BufferedImage master=new BufferedImage(SIZE*AA,SIZE*AA,BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g=master.createGraphics();
        g.scale(AA,AA);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        Shape tile=new RoundRectangle2D.Float(2,2,140,140,64,64);
        g.setPaint(new GradientPaint(14,0,c(0xff4da8f8),118,142,c(0xff432091)));
        g.fill(tile);
        glow(g,tile,3,21,96,0xdd53edf7);
        glow(g,tile,139,86,93,0xe9b26aff);
        glow(g,tile,34,144,80,0xbf182d99);
        glow(g,tile,72,79,72,0xf2060c23);
        g.setPaint(new GradientPaint(72,2,c(0x96ffffff),72,123,c(0x06ffffff)));
        g.setStroke(new BasicStroke(1.35f));
        g.draw(tile);

        Shape vinyl=circle(53);
        g.setPaint(new GradientPaint(50,18,c(0xff273768),91,123,c(0xff100c37)));
        g.fill(vinyl);
        glow(g,vinyl,32,33,41,0xd8429ff0);
        glow(g,vinyl,114,108,40,0xc67942e5);
        for (int i=0;i<2;i++) {
            g.setPaint(new GradientPaint(72,69,c(0x00c6f7ff),29,34,c(i==0?0x66c6f7ff:0x50e1d2ff)));
            g.fill(new Arc2D.Float(20,20,104,104,116,39,Arc2D.PIE));
            g.rotate(Math.PI,72,72);
        }
        g.setStroke(new BasicStroke(.72f));
        for(float r=33;r<=51;r+=3.1f) {
            g.setColor(c(0x2cc6dbff));
            g.draw(circle(r));
        }
        g.setStroke(new BasicStroke(1.5f));
        g.setPaint(new GradientPaint(38,25,c(0xd2edfcff),101,106,c(0x7ebcb3ff)));
        g.draw(vinyl);
        g.setPaint(new GradientPaint(51,48,c(0xff43c9ff),89,97,c(0xffa158ff)));
        g.fill(circle(29));
        glow(g,circle(29),88,92,35,0x777530ff);
        g.setColor(c(0x84eeebff));
        g.setStroke(new BasicStroke(1));
        g.draw(circle(29));

        Path2D.Float play=new Path2D.Float();
        play.moveTo(63,58);
        play.quadTo(63,54,67,56);
        play.lineTo(89,69);
        play.quadTo(94,72,89,75);
        play.lineTo(67,88);
        play.quadTo(63,90,63,86);
        play.closePath();
        g.setColor(Color.WHITE);
        g.fill(play);
        g.dispose();

        BufferedImage image=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB);
        g=image.createGraphics();
        g.drawImage(master.getScaledInstance(SIZE,SIZE,Image.SCALE_AREA_AVERAGING),0,0,null);
        g.dispose();
        ImageIO.write(compact(image),"png",new File(args[0]));
    }
    // Retain antialiased edges and the gradients in a local 256-colour PNG palette.
    private static BufferedImage compact(BufferedImage src) {
        int[] pixels=src.getRGB(0,0,SIZE,SIZE,null,0,SIZE);
        int[] palette=new int[256], distance=new int[pixels.length];
        byte[] map=new byte[pixels.length];
        java.util.Arrays.fill(distance,Integer.MAX_VALUE);
        int next=0;
        for (int i=0;i<palette.length;i++) {
            int ref=palette[i]=pixels[next];
            for (int j=0;j<pixels.length;j++) {
                int value=pixels[j];
                int da=(value>>>24)-(ref>>>24);
                int dr=((value>>16)&255)-((ref>>16)&255);
                int dg=((value>>8)&255)-((ref>>8)&255);
                int db=(value&255)-(ref&255);
                int error=(2*dr*dr+3*dg*dg+2*db*db+4*da*da)*((value>>>24)==255?20:1);
                if (error<distance[j]) {
                    distance[j]=error;
                    map[j]=(byte)i;
                }
            }
            // The next swatch corrects the largest remaining colour difference.
            for (int j=0;j<pixels.length;j++) if(distance[j]>distance[next])next=j;
        }
        // A hint of ordered noise softens contour lines across the large gradients.
        int[] bayer={0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5};
        for(int j=0;j<pixels.length;j++) {
            int value=pixels[j];
            if((value>>>24)!=255||distance[j]==0)continue;
            int bias=(bayer[(j%4)+(j/SIZE%4)*4]-8);
            int best=Integer.MAX_VALUE;
            for(int i=0;i<palette.length;i++) {
                int ref=palette[i];
                if((ref>>>24)!=255)continue;
                int r=((value>>16)&255)-((ref>>16)&255)+bias;
                int g=((value>>8)&255)-((ref>>8)&255)+bias;
                int b=(value&255)-(ref&255)+bias;
                int error=2*r*r+3*g*g+2*b*b;
                if(error<best) { best=error;map[j]=(byte)i; }
            }
        }
        java.awt.image.IndexColorModel colors=new java.awt.image.IndexColorModel(8,256,palette,0,
                true,0,java.awt.image.DataBuffer.TYPE_BYTE);
        BufferedImage icon=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_BYTE_INDEXED,colors);
        icon.getRaster().setDataElements(0,0,SIZE,SIZE,map);
        return icon;
    }
}
