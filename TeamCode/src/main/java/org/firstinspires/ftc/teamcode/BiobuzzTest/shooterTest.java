package org.firstinspires.ftc.teamcode.BiobuzzTest;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.AnalogInput;
import com.qualcomm.robotcore.hardware.CRServo;

import org.firstinspires.ftc.teamcode.mechanisms.Shooter;

@TeleOp(name = "shooterTest", group = "Test")
public class shooterTest extends OpMode {

    private DcMotorEx Shooter;
    private static final double LAUNCHER_TICKS_PER_REV = 28; // Bare goBILDA motor, no gearbox
    private static final double LAUNCHER_START_RPM = 3350; // Motor RPM the shooter starts at each time the program runs
    private static final double RPM_STEP = 50; // How much one D-pad press changes the target RPM
    private static final double LAUNCHER_MIN_RPM = 0;
    private static final double LAUNCHER_MAX_RPM = 6000; // Top speed of a bare goBILDA motor
    private static final double LAUNCHER_VELOCITY_TOLERANCE = 50; // Ticks
    private static final double FLYWHEEL_GEAR_RATIO = 2.2; // Flywheel turns 2.2x slower than the motor



    // Pollen turret gear train: servo gear -> 2nd shaft -> ring gear on the turret bearing
    private static final double SERVO_GEAR_TEETH = 60;   // On the Axon output shaft
    private static final double SHAFT2_IN_TEETH = 20;    // On the 2nd shaft, meshed with the servo gear
    private static final double SHAFT2_OUT_TEETH = 40;   // On the 2nd shaft, meshed with the ring gear
    private static final double RING_GEAR_TEETH = 80;    // Teeth on the outside of the turret bearing
    private static final double TURRET_DEGREES_PER_SERVO_DEGREE =
            (SERVO_GEAR_TEETH / SHAFT2_IN_TEETH) * (SHAFT2_OUT_TEETH / RING_GEAR_TEETH);





    private static final double TURRET_POWER = 1.0; // Full speed of the servo
    private static final double TURRET_LIMIT_DEGREES = 60; // Turret stops at +60 (CW) and -60 (CCW) from where it started
    private static final double ENCODER_MAX_VOLTS = 3.3; // Voltage the Axon 4th wire reads at the top of one turn
    private static final double ENCODER_DIRECTION = 1; // Change to -1 if the angle goes down when the turret turns CW




    private CRServo turret;
    private AnalogInput turretEncoder;
    private double servoZeroAngle; // Servo shaft angle (0-360) when the turret was zeroed



    private boolean shooterOn = false;
    private double targetRpm = LAUNCHER_START_RPM;

    @Override
    public void init() {

        Shooter = hardwareMap.get(DcMotorEx.class, "Shooter");

        Shooter.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
        Shooter.setDirection(DcMotor.Direction.REVERSE);
        Shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
        telemetry.addData("Status", "Initialized");
        telemetry.update();
        turret = hardwareMap.get(CRServo.class, "pollen_turret");
        turretEncoder = hardwareMap.get(AnalogInput.class, "pollen_turret_encoder");
        turret.setDirection(DcMotorSimple.Direction.FORWARD);
        zeroTurret();

    }

    @Override
    public void init_loop() {


        telemetry.addData("Turret Angle", "%.1f", getTurretAngle());

    }

    @Override
    public void start() {

        zeroTurret();

    }

    @Override
    public void loop() {
        if (gamepad1.yWasPressed()) {
            shooterOn = !shooterOn;   // Each press toggles on/off hopefully
        }

        if (gamepad1.dpadUpWasPressed()) {
            targetRpm += RPM_STEP;
        }
        if (gamepad1.dpadDownWasPressed()) {
            targetRpm -= RPM_STEP;
        }
        targetRpm = Math.max(LAUNCHER_MIN_RPM, Math.min(LAUNCHER_MAX_RPM, targetRpm));

        double targetVelocity = targetRpm * LAUNCHER_TICKS_PER_REV / 60.0; // encoder ticks/sec

        Shooter.setVelocity(shooterOn ? targetVelocity : 0);

        double turretAngle = getTurretAngle();
        if (gamepad1.dpad_left && turretAngle > -TURRET_LIMIT_DEGREES) {
            turret.setPower(-TURRET_POWER); // CCW, until it reaches -60
        } else if (gamepad1.dpad_right && turretAngle < TURRET_LIMIT_DEGREES) {
            turret.setPower(TURRET_POWER);  // CW, until it reaches +60
        } else {
            turret.setPower(0);
        }


        boolean readyToShoot = shooterOn //Whatever happens, dont get rid of this
                && Math.abs(Shooter.getVelocity() - targetVelocity) < LAUNCHER_VELOCITY_TOLERANCE;

        telemetry.addData("Controls", "Y = on/off, D-pad up/down = +/- 50 RPM, left/right = turret");
        telemetry.addData("Shooter On", shooterOn);
        telemetry.addData("Shooter Ready", readyToShoot);
        telemetry.addData("Shooter Velocity", Shooter.getVelocity()); //future reference, always leave telemetry on the bottom
        telemetry.addData("Shooter RPM", "%.0f", Shooter.getVelocity() * 60.0 / LAUNCHER_TICKS_PER_REV);
        telemetry.addData("Target RPM", "%.0f", targetRpm);
        telemetry.addData("Target Flywheel RPM", "%.0f", targetRpm / FLYWHEEL_GEAR_RATIO);
        telemetry.addData("Flywheel RPM", "%.0f", Shooter.getVelocity() * 60.0 / LAUNCHER_TICKS_PER_REV / FLYWHEEL_GEAR_RATIO);
        telemetry.addData("Turret Angle", "%.1f", turretAngle);
        telemetry.addData("Turret Encoder Volts", "%.3f", turretEncoder.getVoltage());


    }



    // Servo shaft angle from the Axon's 4th wire: 0 volts = 0 degrees, ENCODER_MAX_VOLTS = 360 degrees
    private double readServoAngle() {
        return turretEncoder.getVoltage() / ENCODER_MAX_VOLTS * 360.0;
    }

    // Makes the current turret position read 0
    private void zeroTurret() {
        servoZeroAngle = readServoAngle();
    }

    // Turret degrees from the zero point: + is CW, - is CCW
    private double getTurretAngle() {
        double servoChange = readServoAngle() - servoZeroAngle;
        // The reading jumps from 360 back to 0 at one spot on the shaft.
        // If the zero point is near that spot, this keeps a small move from looking like a whole turn.
        if (servoChange > 180) {
            servoChange -= 360;
        } else if (servoChange < -180) {
            servoChange += 360;
        }
        return servoChange * TURRET_DEGREES_PER_SERVO_DEGREE * ENCODER_DIRECTION;
    }




}