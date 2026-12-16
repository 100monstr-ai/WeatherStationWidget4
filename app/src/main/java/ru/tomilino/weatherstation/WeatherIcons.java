package ru.tomilino.weatherstation;

import android.graphics.*;

public class WeatherIcons {

    public static Bitmap make(int code, boolean day) {

        Bitmap bitmap = Bitmap.createBitmap(
            240, 200, Bitmap.Config.ARGB_8888
        );

        Canvas c = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        if (code < 0) {
            p.setColor(0xFF5893B5);
            p.setTextSize(100);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText("?", 120, 140, p);
            return bitmap;
        }

        boolean snow =
            (code >= 71 && code <= 77)
            || code == 85 || code == 86;

        boolean rain =
            (code >= 51 && code <= 67)
            || (code >= 80 && code <= 82);

        boolean thunder = code >= 95;
        boolean fog = code == 45 || code == 48;

        if (code <= 2) {

            float x = code == 0 ? 120 : 83;
            float y = code == 0 ? 100 : 77;
            float radius = code == 0 ? 61 : 47;

            if (day) {
                p.setColor(0xFFFFAD00);
                p.setStrokeWidth(10);
                p.setStrokeCap(Paint.Cap.ROUND);

                for (int i = 0; i < 12; i++) {
                    double a = Math.PI * i / 6;

                    c.drawLine(
                        x + (float)Math.cos(a) * (radius + 9),
                        y + (float)Math.sin(a) * (radius + 9),
                        x + (float)Math.cos(a) * (radius + 24),
                        y + (float)Math.sin(a) * (radius + 24),
                        p
                    );
                }

                p.setShader(new RadialGradient(
                    x - 12, y - 15, radius + 15,
                    0xFFFFF598, 0xFFFFA700,
                    Shader.TileMode.CLAMP
                ));

                c.drawCircle(x, y, radius, p);
                p.setShader(null);

            } else {

                p.setColor(0xFFFFE69D);

                Path moon = new Path();
                moon.addCircle(
                    x, y, radius, Path.Direction.CW
                );

                Path cut = new Path();
                cut.addCircle(
                    x + 23, y - 17,
                    radius * 0.9f, Path.Direction.CW
                );

                moon.op(cut, Path.Op.DIFFERENCE);
                c.drawPath(moon, p);
            }
        }

        if (code != 0) {

            float offset = code <= 2 ? 18 : 0;

            p.setShader(new LinearGradient(
                0, 40, 0, 150,
                new int[]{
                    0xFFFFFFFF,
                    0xFFE6F4FF,
                    0xFF86B5E5
                },
                null,
                Shader.TileMode.CLAMP
            ));

            Path cloud = new Path();

            cloud.moveTo(44 + offset, 147);

            cloud.cubicTo(
                0 + offset, 143,
                3 + offset, 80,
                51 + offset, 83
            );

            cloud.cubicTo(
                63 + offset, 15,
                151 + offset, 10,
                163 + offset, 78
            );

            cloud.cubicTo(
                221 + offset, 68,
                233 + offset, 147,
                180 + offset, 147
            );

            cloud.close();

            c.drawPath(cloud, p);
            p.setShader(null);
        }

        if (rain) {
            p.setColor(0xFF148CE2);
            p.setStrokeWidth(9);
            p.setStrokeCap(Paint.Cap.ROUND);

            for (int i = 0; i < 3; i++) {
                float x = 70 + 45 * i;
                c.drawLine(x, 160, x - 9, 185, p);
            }
        }

        if (snow) {
            p.setColor(0xFF3389C9);
            p.setStrokeWidth(4);
            p.setStrokeCap(Paint.Cap.ROUND);

            for (int i = 0; i < 3; i++) {
                float x = 65 + i * 48;

                for (int a = 0; a < 3; a++) {
                    double angle = a * Math.PI / 3;
                    float dx = (float)Math.cos(angle) * 13;
                    float dy = (float)Math.sin(angle) * 13;

                    c.drawLine(
                        x - dx, 174 - dy,
                        x + dx, 174 + dy, p
                    );
                }
            }
        }

        if (thunder) {
            p.setColor(0xFFFFBA00);

            Path bolt = new Path();

            bolt.moveTo(110, 125);
            bolt.lineTo(86, 165);
            bolt.lineTo(108, 165);
            bolt.lineTo(96, 199);
            bolt.lineTo(149, 151);
            bolt.lineTo(124, 151);
            bolt.lineTo(142, 125);
            bolt.close();

            c.drawPath(bolt, p);
        }

        if (fog) {
            p.setColor(0xFF7194AE);
            p.setStrokeWidth(7);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(35, 162, 200, 162, p);
            c.drawLine(55, 182, 180, 182, p);
        }

        return bitmap;
    }
}