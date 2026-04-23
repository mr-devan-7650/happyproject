import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.util.*;

public class BackendServer {

    // Pseudo-Database
    static class Crop {
        int id; String type, category, name, farm, location, badge, img, desc, unit;
        double price, previous_price; int quantity;
        public Crop(int id, String type, String category, String name, String farm, String location, double price, double previous_price, int quantity, String unit, String badge, String img, String desc) {
            this.id = id; this.type = type; this.category = category; this.name = name; this.farm = farm; this.location = location;
            this.price = price; this.previous_price = previous_price; this.quantity = quantity; this.unit = unit; this.badge = badge; this.img = img; this.desc = desc;
        }
        
        public String toJson(boolean isBestDeal) {
            String trendIcon = (price > previous_price) ? "📈 Price Increasing" : ((price < previous_price) ? "📉 Price Decreasing" : "➖ Stable");
            String trendColor = (price > previous_price) ? "red" : ((price < previous_price) ? "green" : "gray");
            boolean lowStock = quantity < 10;

            return String.format(Locale.US,
                "{\"id\":%d,\"type\":\"%s\",\"category\":\"%s\",\"name\":\"%s\",\"farm\":\"%s\",\"location\":\"%s\",\"price\":%.2f,\"previous_price\":%.2f,\"quantity\":%d,\"unit\":\"%s\",\"badge\":\"%s\",\"img\":\"%s\",\"desc\":\"%s\",\"trendIcon\":\"%s\",\"trendColor\":\"%s\",\"isBestDeal\":%b,\"isLowStock\":%b}",
                id, type, category, name, farm, location, price, previous_price, quantity, unit, badge, img, desc, trendIcon, trendColor, isBestDeal, lowStock);
        }
    }

    static List<Crop> cropsDB = new ArrayList<>(Arrays.asList(
        new Crop(1, "Tomatoes", "Vegetables", "Farm Fresh Tomatoes", "Green Valley", "North Region", 3.50, 3.20, 150, "kg", "Organic", "assets/tomatoes.png", "Fresh organic tomatoes."),
        new Crop(7, "Tomatoes", "Vegetables", "Red Tomatoes", "East Side", "East Region", 3.00, 3.50, 8, "kg", "Fresh", "assets/tomatoes.png", "Juicy red tomatoes on sale."),
        new Crop(2, "Wheat", "Grains", "Golden Wheat", "Sunrise Acres", "South Region", 1.20, 1.20, 800, "kg", "Premium", "assets/wheat.png", "High-quality golden wheat."),
        new Crop(3, "Potatoes", "Vegetables", "Organic Potatoes", "Heritage Roots", "West Region", 2.10, 2.30, 5, "kg", "Organic", "assets/potatoes.png", "Earthy and nutrient-rich."),
        new Crop(4, "Carrots", "Vegetables", "Fresh Carrots", "Happy Soil", "North Region", 1.80, 1.70, 120, "kg", "Fresh", "assets/carrots.png", "Crunchy sweet carrots."),
        new Crop(5, "Apples", "Fruits", "Sweet Apples", "Orchard Hills", "East Region", 4.50, 4.50, 200, "kg", "Premium", "assets/apples.png", "Crisp sweet apples.")
    ));

    static List<String> notificationsDB = new ArrayList<>();
    static List<String> ordersDB = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        
        server.createContext("/api/crops", new CropsHandler());
        server.createContext("/api/recommend", new RecommendHandler());
        server.createContext("/api/weather", new WeatherHandler());
        server.createContext("/api/order", new OrderHandler());
        server.createContext("/api/dashboard", new DashboardHandler());

        server.setExecutor(null); // creates a default executor
        server.start();
        System.out.println("Java Backend Server is running on port 8080");
    }

    static void setCorsHeaders(HttpExchange t) {
        t.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        t.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        t.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
    }

    static Map<String, String> parseQueryParams(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null) return map;
        for (String param : query.split("&")) {
            String[] entry = param.split("=");
            if (entry.length > 1) {
                map.put(entry[0], entry[1]);
            }
        }
        return map;
    }

    // 1. Marketplace & Best Deals Logic
    static class CropsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange t) throws IOException {
            setCorsHeaders(t);
            if (t.getRequestMethod().equalsIgnoreCase("OPTIONS")) { t.sendResponseHeaders(204, -1); return; }

            // DB Best prices query logic
            Map<String, Double> minPrices = new HashMap<>();
            for (Crop c : cropsDB) {
                minPrices.put(c.type, Math.min(minPrices.getOrDefault(c.type, Double.MAX_VALUE), c.price));
            }

            Map<String, String> params = parseQueryParams(t.getRequestURI().getQuery());
            String locCheck = params.getOrDefault("location", "");
            locCheck = locCheck.replace("%20", " ");

            List<String> jsonArray = new ArrayList<>();
            for (Crop c : cropsDB) {
                if (locCheck.isEmpty() || c.location.equalsIgnoreCase(locCheck)) {
                    boolean isBest = (c.price == minPrices.get(c.type));
                    jsonArray.add(c.toJson(isBest));
                }
            }

            String response = "[" + String.join(",", jsonArray) + "]";
            t.getResponseHeaders().add("Content-Type", "application/json");
            t.sendResponseHeaders(200, response.getBytes().length);
            OutputStream os = t.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }

    // 2. Crop Recommendation Backend Logic
    static class RecommendHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange t) throws IOException {
            setCorsHeaders(t);
            Map<String, String> params = parseQueryParams(t.getRequestURI().getQuery());
            String soil = params.getOrDefault("soil", "");
            String season = params.getOrDefault("season", "");
            String water = params.getOrDefault("water", "");

            String recommendation = "Corn, Sorghum";
            String rule = "General fallback";

            if (soil.equalsIgnoreCase("Black") && season.equalsIgnoreCase("Kharif")) {
                recommendation = "Cotton, Soybean"; rule = "(Black Soil + Kharif)";
            } else if (soil.equalsIgnoreCase("Sandy") && water.equalsIgnoreCase("Low")) {
                recommendation = "Millet"; rule = "(Sandy Soil + Low Water)";
            } else if (season.equalsIgnoreCase("Rabi")) {
                recommendation = "Wheat, Gram"; rule = "(Rabi Season)";
            }

            String response = "{\"recommendation\":\"" + recommendation + "\", \"rule\":\"" + rule + "\"}";
            t.getResponseHeaders().add("Content-Type", "application/json");
            t.sendResponseHeaders(200, response.getBytes().length);
            OutputStream os = t.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }

    // 3. Weather Suggestion Logic
    static class WeatherHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange t) throws IOException {
            setCorsHeaders(t);
            Map<String, String> params = parseQueryParams(t.getRequestURI().getQuery());
            String season = params.getOrDefault("season", "");

            String suggestion = "Awaiting input...";
            if (season.equalsIgnoreCase("Rainy")) {
                suggestion = "<span style='color: blue;'>🌧️ Avoid irrigation. Natural moisture is sufficient.</span>";
            } else if (season.equalsIgnoreCase("Summer")) {
                suggestion = "<span style='color: red;'>☀️ Increase watering to counter high evaporation.</span>";
            } else if (season.equalsIgnoreCase("Winter")) {
                suggestion = "<span style='color: darkgreen;'>❄️ Moderate watering. Protect crops from frost.</span>";
            }

            String response = "{\"suggestion\":\"" + suggestion + "\"}";
            t.getResponseHeaders().add("Content-Type", "application/json");
            t.sendResponseHeaders(200, response.getBytes().length);
            OutputStream os = t.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }

    // 4. Order Logic (DB Interaction)
    static class OrderHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange t) throws IOException {
            setCorsHeaders(t);
            if (t.getRequestMethod().equalsIgnoreCase("OPTIONS")) { t.sendResponseHeaders(204, -1); return; }
            
            Map<String, String> params = parseQueryParams(t.getRequestURI().getQuery());
            int id = Integer.parseInt(params.getOrDefault("id", "0"));

            String response = "{\"success\":false}";
            for (Crop c : cropsDB) {
                if (c.id == id && c.quantity > 0) {
                    c.quantity -= 1; // UPDATE DB
                    String orderId = "#ORD-" + (int)(Math.random() * 9000 + 1000);
                    
                    // Insert to DBs
                    ordersDB.add("{\"id\":\"" + orderId + "\",\"product\":\"" + c.name + "\",\"qty\":\"1kg\",\"status\":\"Pending\"}");
                    notificationsDB.add("New Order placed for " + c.name + " (" + orderId + ")");

                    response = "{\"success\":true, \"message\":\"" + c.name + " ordered successfully!\"}";
                    break;
                }
            }

            t.getResponseHeaders().add("Content-Type", "application/json");
            t.sendResponseHeaders(200, response.getBytes().length);
            OutputStream os = t.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }

    // 5. Dashboard Data
    static class DashboardHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange t) throws IOException {
            setCorsHeaders(t);
            
            String orders = "[" + String.join(",", ordersDB) + "]";
            
            List<String> formattedNotifs = new ArrayList<>();
            for(String n : notificationsDB) {
                formattedNotifs.add("\"" + n + "\"");
            }
            String notifs = "[" + String.join(",", formattedNotifs) + "]";

            String response = "{\"orders\":" + orders + ", \"notifications\":" + notifs + "}";
            t.getResponseHeaders().add("Content-Type", "application/json");
            t.sendResponseHeaders(200, response.getBytes().length);
            OutputStream os = t.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }
}
