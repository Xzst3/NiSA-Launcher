package io.github.ybshayu.ns.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;

/** Keep existing city IDs for preferences only. All name and coordinate lookups stay local. */
public final class WeatherCities {
    private WeatherCities() {}

    public static final String[][] LIST = {
            {"北京", "110000"}, {"上海", "310000"}, {"天津", "120000"}, {"重庆", "500000"},
            {"石家庄", "130100"}, {"太原", "140100"}, {"呼和浩特", "150100"},
            {"沈阳", "210100"}, {"大连", "210200"}, {"长春", "220100"}, {"哈尔滨", "230100"},
            {"南京", "320100"}, {"无锡", "320200"}, {"徐州", "320300"}, {"常州", "320400"},
            {"苏州", "320500"}, {"南通", "320600"},
            {"杭州", "330100"}, {"宁波", "330200"}, {"温州", "330300"}, {"嘉兴", "330400"},
            {"绍兴", "330600"}, {"金华", "330700"}, {"台州", "331000"},
            {"合肥", "340100"}, {"芜湖", "340200"},
            {"福州", "350100"}, {"厦门", "350200"}, {"泉州", "350500"},
            {"南昌", "360100"}, {"赣州", "360700"},
            {"济南", "370100"}, {"青岛", "370200"}, {"淄博", "370300"}, {"烟台", "370600"},
            {"潍坊", "370700"}, {"临沂", "371300"},
            {"郑州", "410100"}, {"洛阳", "410300"}, {"新乡", "410700"}, {"南阳", "411300"},
            {"武汉", "420100"}, {"黄石", "420200"}, {"十堰", "420300"}, {"宜昌", "420500"},
            {"襄阳", "420600"}, {"孝感", "420900"}, {"荆州", "421000"},
            {"长沙", "430100"}, {"株洲", "430200"}, {"湘潭", "430300"}, {"衡阳", "430400"},
            {"广州", "440100"}, {"深圳", "440300"}, {"珠海", "440400"}, {"汕头", "440500"},
            {"佛山", "440600"}, {"江门", "440700"}, {"湛江", "440800"}, {"惠州", "441300"},
            {"东莞", "441900"}, {"中山", "442000"},
            {"南宁", "450100"}, {"柳州", "450200"}, {"桂林", "450300"},
            {"海口", "460100"}, {"三亚", "460200"},
            {"成都", "510100"}, {"泸州", "510500"}, {"德阳", "510600"}, {"绵阳", "510700"},
            {"南充", "511300"}, {"宜宾", "511500"},
            {"贵阳", "520100"}, {"遵义", "520300"},
            {"昆明", "530100"}, {"丽江", "530700"}, {"大理", "532900"},
            {"拉萨", "540100"},
            {"西安", "610100"}, {"宝鸡", "610300"}, {"咸阳", "610400"}, {"榆林", "610800"},
            {"兰州", "620100"}, {"天水", "620500"},
            {"西宁", "630100"}, {"银川", "640100"}, {"乌鲁木齐", "650100"},
    };

    static String nameFor(int id) {
        for (String[] pair : LIST) if (id == Integer.parseInt(pair[1])) return pair[0];
        return "";
    }

    static final class Place {
        final String city;
        final double lat, lon;

        Place(String city, double lat, double lon) {
            if (!(lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180))
                throw new IllegalArgumentException("Invalid weather location");
            this.city = city == null || city.isEmpty() ? "本地" : city;
            this.lat = Math.round(lat * 100) / 100d;
            this.lon = Math.round(lon * 100) / 100d;
        }
    }

    // The GeoNames rows are ordered by rank then population. Read once per location
    // change, off the main thread. Do not keep thousands of city objects in memory.
    static Place lookup(Reader source, Place guess, String manual) throws IOException {
        BufferedReader rows = new BufferedReader(source);
        Place match = null, nearby = null;
        double best = 80 * 80, closest = 20 * 20;
        int bestRank = Integer.MAX_VALUE;
        String prefix = guess == null ? manual + "\t" : null;
        String line;
        while ((line = rows.readLine()) != null) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (prefix != null && !line.startsWith(prefix)) continue;
            String[] parts = line.split("\t");
            if (parts.length != 5) continue;
            double lat = Integer.parseInt(parts[2]) / 100d;
            if (guess != null && Math.abs(guess.lat - lat) > .73) continue;
            double lon = Integer.parseInt(parts[3]) / 100d;
            if (guess == null) return new Place(parts[0], lat, lon);
            double x = (guess.lon - lon) * Math.cos(Math.toRadians((guess.lat + lat) * .5));
            double y = guess.lat - lat;
            double distance = (x * x + y * y) * 111.2 * 111.2;
            if (distance <= best && (parts[1].equalsIgnoreCase(guess.city) || parts[0].equals(guess.city))) {
                best = distance;
                match = new Place(parts[0], lat, lon);
            }
            int rank = Integer.parseInt(parts[4]);
            if (distance <= 400 && (rank < bestRank || rank == bestRank && distance < closest)) {
                bestRank = rank;
                closest = distance;
                nearby = new Place(parts[0], lat, lon);
            }
        }
        if (guess == null) throw new IOException("城市未收录");
        return match != null ? match : nearby != null ? nearby : guess;
    }
}
