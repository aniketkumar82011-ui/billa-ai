// Real live weather via Open-Meteo (free, no API key required)
const WEATHER_CODES = {
  0: { en: "Clear sky", hi: "साफ़ आसमान" },
  1: { en: "Mainly clear", hi: "मुख्यतः साफ़" },
  2: { en: "Partly cloudy", hi: "आंशिक बादल" },
  3: { en: "Overcast", hi: "घने बादल" },
  45: { en: "Fog", hi: "कोहरा" },
  48: { en: "Depositing rime fog", hi: "घना कोहरा" },
  51: { en: "Light drizzle", hi: "हल्की बूंदाबांदी" },
  53: { en: "Moderate drizzle", hi: "मध्यम बूंदाबांदी" },
  55: { en: "Dense drizzle", hi: "तेज़ बूंदाबांदी" },
  61: { en: "Slight rain", hi: "हल्की बारिश" },
  63: { en: "Moderate rain", hi: "मध्यम बारिश" },
  65: { en: "Heavy rain", hi: "भारी बारिश" },
  71: { en: "Slight snow", hi: "हल्की बर्फबारी" },
  80: { en: "Slight rain showers", hi: "हल्की बौछारें" },
  81: { en: "Moderate rain showers", hi: "मध्यम बौछारें" },
  82: { en: "Violent rain showers", hi: "तेज़ बौछारें" },
  95: { en: "Thunderstorm", hi: "आंधी-तूफ़ान" },
};

export async function fetchWeather({ city, lat, lon }) {
  let latitude = lat;
  let longitude = lon;
  let locationName = city || "Current Location";

  if ((latitude == null || longitude == null) && city) {
    const geoUrl = `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(city)}&count=1&language=en&format=json`;
    const geoResp = await fetch(geoUrl, { signal: AbortSignal.timeout(8000) });
    if (!geoResp.ok) {
      throw new Error(`Geocoding service returned HTTP ${geoResp.status}`);
    }
    const geoData = await geoResp.json();
    const first = geoData?.results?.[0];
    if (!first) {
      return { found: false, message: `City '${city}' not found.` };
    }
    latitude = first.latitude;
    longitude = first.longitude;
    locationName = [first.name, first.admin1, first.country]
      .filter(Boolean)
      .join(", ");
  }

  if (latitude == null || longitude == null) {
    // Default gracefully to New Delhi, India when no city/coordinates supplied
    latitude = 28.6139;
    longitude = 77.209;
    locationName = "New Delhi, India";
  }

  const weatherUrl =
    `https://api.open-meteo.com/v1/forecast?latitude=${encodeURIComponent(latitude)}` +
    `&longitude=${encodeURIComponent(longitude)}` +
    `&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m` +
    `&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code` +
    `&timezone=auto&forecast_days=5`;

  const wResp = await fetch(weatherUrl, { signal: AbortSignal.timeout(8000) });
  if (!wResp.ok) {
    throw new Error(`Weather API returned HTTP ${wResp.status}`);
  }
  const wData = await wResp.json();
  const code = wData.current?.weather_code ?? 0;
  const condition = WEATHER_CODES[code] || { en: "Variable", hi: "बदलता मौसम" };

  return {
    found: true,
    source: "Open-Meteo (live)",
    location: locationName,
    latitude,
    longitude,
    timezone: wData.timezone,
    current: {
      temperatureC: wData.current?.temperature_2m,
      feelsLikeC: wData.current?.apparent_temperature,
      humidityPercent: wData.current?.relative_humidity_2m,
      windSpeedKmh: wData.current?.wind_speed_10m,
      conditionEn: condition.en,
      conditionHi: condition.hi,
      weatherCode: code,
    },
    daily: (wData.daily?.time || []).map((date, idx) => {
      const dCode = wData.daily.weather_code?.[idx] ?? 0;
      const dCond = WEATHER_CODES[dCode] || { en: "Variable", hi: "बदलता" };
      return {
        date,
        maxC: wData.daily.temperature_2m_max?.[idx],
        minC: wData.daily.temperature_2m_min?.[idx],
        rainChancePercent: wData.daily.precipitation_probability_max?.[idx],
        conditionEn: dCond.en,
        conditionHi: dCond.hi,
      };
    }),
  };
}
