package dev.marocto.cleanhome;

import java.util.Calendar;
import java.util.Date;

/** Время словами. Сами слова лежат в переводах. */
final class Words {
    private static String say(String[] w, int n) { return n < 20 ? w[n] : w[18 + n / 10] + (n % 10 == 0 ? "" : " " + w[n % 10]); }
    static String time(Date d) {
        android.content.res.Resources r = Home.words(); Calendar c = Calendar.getInstance(); c.setTime(d); int m = c.get(Calendar.MINUTE); String[] hours = r.getString(R.string.num_hours).split(","), mins = r.getString(R.string.num_minutes).split(",");
        return say(hours, c.get(Calendar.HOUR_OF_DAY)) + " " + (m == 0 ? r.getString(R.string.num_sharp) : (m < 10 ? hours[0] + " " : "") + say(mins, m));
    }
}
