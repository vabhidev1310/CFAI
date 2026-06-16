import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.swing.*;

public class EnhancedAdaptiveSimulation extends JPanel implements ActionListener {

    private static final int SCREEN_WIDTH = 800;
    private static final int SCREEN_HEIGHT = 600;
    private static final int DELAY = 16;

    private static final Color COLOR_ROAD = new Color(25, 25, 30);
    private static final Color COLOR_MARKING = new Color(220, 220, 220);
    private static final Color COLOR_EGO_CAR = new Color(50, 100, 255);
    private static final Color COLOR_OTHER_CAR = new Color(255, 60, 60);

    private static final double CRUISE_SPEED = 15.0;
    private static final int OPPOSITE_CAR_BASE_SPEED = 6;

    private static final int MAX_BEAM_LENGTH_EXPANDED = 700;
    private static final int MAX_BEAM_LENGTH_NORMAL = 550;
    private static final int MAX_BEAM_LENGTH_DIMMED = 300;

    private static final int BEAM_WIDTH_EXPANDED = 420;
    private static final int BEAM_WIDTH_NORMAL = 320;
    private static final int BEAM_WIDTH_NARROW = 140;

    private static final int BEAM_ALPHA_EXPANDED = 90;
    private static final int BEAM_ALPHA_NORMAL = 60;
    private static final int BEAM_ALPHA_DIMMED = 20;

    private final int LEFT_LANE_X = 300;
    private final int RIGHT_LANE_X = 500;

    private Rectangle egoCar;

    private final List<Rectangle> oppCars = new ArrayList<>();
    private final List<Double> oppSpeedOffsets = new ArrayList<>();

    private Timer timer;
    private long frameCount = 0;

    private double currentEgoSpeed = CRUISE_SPEED;
    private double roadMarkingY = 0;

    private String systemStatus = "CRUISING";

    private double currentBeamWidth = BEAM_WIDTH_NORMAL;
    private double currentBeamLength = MAX_BEAM_LENGTH_NORMAL;
    private double currentBeamAlpha = BEAM_ALPHA_NORMAL;

    private final Random rnd = new Random();

    // 10 sec spawn interval (60 FPS × 10)
    private final int FRAMES_PER_SPAWN = 300;

    public EnhancedAdaptiveSimulation() {
        setPreferredSize(new Dimension(SCREEN_WIDTH, SCREEN_HEIGHT));
        setBackground(new Color(15, 35, 15));

        egoCar = new Rectangle(LEFT_LANE_X - 25, SCREEN_HEIGHT - 120, 50, 90);

        timer = new Timer(DELAY, this);
        timer.start();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;

        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        drawRoad(g2d);
        drawSmartHeadlights(g2d);
        drawCars(g2d);
        drawHUD(g2d);
    }

    private void drawSmartHeadlights(Graphics2D g2d) {
        int sourceX = (int) egoCar.getCenterX();
        int sourceY = egoCar.y;
        int beamEndY = sourceY - (int) currentBeamLength;
        int laneDividerX = 400; // Middle of the two lanes

        // Lane 1 beam (left side - always full brightness)
        Path2D lane1Cone = new Path2D.Double();
        lane1Cone.moveTo(sourceX, sourceY);
        lane1Cone.lineTo(sourceX - currentBeamWidth, beamEndY);
        lane1Cone.lineTo(laneDividerX, beamEndY);
        lane1Cone.closePath();
        Area lane1Beam = new Area(lane1Cone);

        // Lane 2 beam (right side - will be dimmed if vehicle detected)
        Path2D lane2Cone = new Path2D.Double();
        lane2Cone.moveTo(sourceX, sourceY);
        lane2Cone.lineTo(laneDividerX, beamEndY);
        lane2Cone.lineTo(sourceX + currentBeamWidth, beamEndY);
        lane2Cone.closePath();
        Area lane2Beam = new Area(lane2Cone);

        boolean anyInBeam = false;

        for (Rectangle opp : oppCars) {
            if (opp.y + opp.height < egoCar.y && opp.y > beamEndY) {
                anyInBeam = true;
                break;
            }
        }

        systemStatus = anyInBeam ? "OPPOSITE VEHICLE - DIMMING LANE 2" : "CRUISING";

        // Draw Lane 1 beam at full brightness
        int alphaLane1 = (int) currentBeamAlpha;
        Color beamStartLane1 = new Color(220, 240, 255, alphaLane1);
        Color beamEndColor = new Color(255, 255, 255, 0);

        g2d.setPaint(new RadialGradientPaint(
                new Point(sourceX, sourceY),
                (float) currentBeamLength,
                new float[]{0f, 1f},
                new Color[]{beamStartLane1, beamEndColor}
        ));
        g2d.fill(lane1Beam);

        // Draw Lane 2 beam with reduced brightness when vehicle detected
        int alphaLane2 = anyInBeam ? (int)(currentBeamAlpha * 0.3) : (int) currentBeamAlpha;
        Color beamStartLane2 = new Color(220, 240, 255, alphaLane2);

        g2d.setPaint(new RadialGradientPaint(
                new Point(sourceX, sourceY),
                (float) currentBeamLength,
                new float[]{0f, 1f},
                new Color[]{beamStartLane2, beamEndColor}
        ));
        g2d.fill(lane2Beam);
    }

    private Area calculateShadow(int sourceX, int sourceY, int beamEndY, Rectangle obstacle) {
        int obsBottom = obstacle.y + obstacle.height;
        int obsLeft = obstacle.x - 5;
        int obsRight = obstacle.x + obstacle.width + 5;

        double denom = obsBottom - sourceY;
        if (denom == 0) denom = 0.1;

        double projLeftX = sourceX + (beamEndY - sourceY) * ((obsLeft - sourceX) / denom);
        double projRightX = sourceX + (beamEndY - sourceY) * ((obsRight - sourceX) / denom);

        Path2D path = new Path2D.Double();
        path.moveTo(obsLeft, obsBottom);
        path.lineTo(projLeftX, beamEndY);
        path.lineTo(projRightX, beamEndY);
        path.lineTo(obsRight, obsBottom);
        path.closePath();

        return new Area(path);
    }

    private void drawRoad(Graphics2D g2d) {
        g2d.setColor(COLOR_ROAD);
        g2d.fillRect(200, 0, 400, SCREEN_HEIGHT);

        g2d.setColor(COLOR_MARKING);
        g2d.fillRect(195, 0, 5, SCREEN_HEIGHT);
        g2d.fillRect(600, 0, 5, SCREEN_HEIGHT);

        int dash = 90, gap = 90, cycle = dash + gap;

        for (int y = -cycle; y < SCREEN_HEIGHT; y += cycle)
            g2d.fillRect(395, (int) (y + roadMarkingY), 10, dash);
    }

    private void drawCars(Graphics2D g2d) {
        // Draw opposite vehicles with their headlights
        for (Rectangle opp : oppCars) {
            // Draw headlights for opposite vehicle
            drawOppositeVehicleHeadlights(g2d, opp);
            
            // Draw the vehicle body
            g2d.setColor(COLOR_OTHER_CAR);
            g2d.fill(new RoundRectangle2D.Double(opp.x, opp.y, opp.width, opp.height, 10, 10));
        }

        g2d.setColor(COLOR_EGO_CAR);
        g2d.fill(new RoundRectangle2D.Double(egoCar.x, egoCar.y, egoCar.width, egoCar.height, 10, 10));
    }

    private void drawOppositeVehicleHeadlights(Graphics2D g2d, Rectangle oppCar) {
        int sourceX = (int) oppCar.getCenterX();
        int sourceY = oppCar.y + oppCar.height; // Bottom of opposite vehicle
        int beamLength = 400;
        int beamWidth = 150;
        int beamEndY = sourceY + beamLength;
        int laneDividerX = 400;

        // Lane 2 beam (left side of opposite vehicle - toward lane divider)
        Path2D lane2Cone = new Path2D.Double();
        lane2Cone.moveTo(sourceX, sourceY);
        lane2Cone.lineTo(sourceX - beamWidth, beamEndY);
        lane2Cone.lineTo(laneDividerX, beamEndY);
        lane2Cone.closePath();
        Area lane2Beam = new Area(lane2Cone);

        // Lane 1 beam (right side of opposite vehicle)
        Path2D lane1Cone = new Path2D.Double();
        lane1Cone.moveTo(sourceX, sourceY);
        lane1Cone.lineTo(laneDividerX, beamEndY);
        lane1Cone.lineTo(sourceX + beamWidth, beamEndY);
        lane1Cone.closePath();
        Area lane1Beam = new Area(lane1Cone);

        // Check if ego car is in the opposite vehicle's beam
        boolean egoInBeam = false;
        if (egoCar.y < beamEndY && egoCar.y + egoCar.height > sourceY) {
            egoInBeam = true;
        }

        // Draw Lane 2 beam with reduced brightness when ego car detected
        int alphaLane2 = egoInBeam ? 20 : 60;
        Color beamStartLane2 = new Color(255, 200, 100, alphaLane2);
        Color beamEndColor = new Color(255, 200, 100, 0);

        g2d.setPaint(new RadialGradientPaint(
                new Point(sourceX, sourceY),
                beamLength,
                new float[]{0f, 1f},
                new Color[]{beamStartLane2, beamEndColor}
        ));
        g2d.fill(lane2Beam);

        // Draw Lane 1 beam at full brightness
        int alphaLane1 = 60;
        Color beamStartLane1 = new Color(255, 200, 100, alphaLane1);

        g2d.setPaint(new RadialGradientPaint(
                new Point(sourceX, sourceY),
                beamLength,
                new float[]{0f, 1f},
                new Color[]{beamStartLane1, beamEndColor}
        ));
        g2d.fill(lane1Beam);
    }

    private void drawHUD(Graphics2D g2d) {
        g2d.setColor(new Color(0, 0, 0, 150));
        g2d.fillRoundRect(10, 10, 200, 100, 15, 15);

        g2d.setColor(Color.WHITE);
        g2d.drawString("STATUS: " + systemStatus, 20, 40);
        g2d.drawString("OPP CARS: " + oppCars.size(), 20, 70);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        frameCount++;

        // 🔥 spawn every 20 seconds
        if (frameCount % FRAMES_PER_SPAWN == 0) {

            Rectangle r = new Rectangle(
                    RIGHT_LANE_X - 25 + rnd.nextInt(11) - 5,
                    -200,
                    50,
                    90
            );

            oppCars.add(r);
            oppSpeedOffsets.add(rnd.nextDouble() * 2 - 1);

            System.out.println("Opp vehicle spawned at t = " + frameCount / 60 + " sec");
        }

        // 🔥 update and remove off-screen cars
        for (int i = 0; i < oppCars.size(); i++) {
            Rectangle opp = oppCars.get(i);
            opp.y += OPPOSITE_CAR_BASE_SPEED + oppSpeedOffsets.get(i);

            if (opp.y > SCREEN_HEIGHT + 200) {
                oppCars.remove(i);
                oppSpeedOffsets.remove(i);
                i--;
            }
        }

        // Beam adjustment logic - keep full beam but dim right side when vehicle detected
        boolean carInBeam = false;
        int beamEnd = egoCar.y - (int) currentBeamLength;

        for (Rectangle opp : oppCars) {
            if (opp.y + opp.height < egoCar.y && opp.y > beamEnd) {
                carInBeam = true;
                break;
            }
        }

        // Keep beam at expanded length and width always
        double targetLength = MAX_BEAM_LENGTH_EXPANDED;
        double targetWidth = BEAM_WIDTH_EXPANDED;
        double targetAlpha = BEAM_ALPHA_EXPANDED;

        double lerp = 0.1;
        currentBeamLength += (targetLength - currentBeamLength) * lerp;
        currentBeamWidth += (targetWidth - currentBeamWidth) * lerp;
        currentBeamAlpha += (targetAlpha - currentBeamAlpha) * lerp;

        // road illusion
        roadMarkingY += currentEgoSpeed;
        if (roadMarkingY > 180) roadMarkingY = 0;

        repaint();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("ADAS Simulation - Opp Cars Every 20 Seconds");
            f.add(new EnhancedAdaptiveSimulation());
            f.pack();
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setLocationRelativeTo(null);
            f.setVisible(true);
        });
    }
}