import requests, re

OVERPASS = "https://overpass-api.de/api/interpreter"

def nearest_road(lat, lon, radius=40):
    q = f"""
    [out:json][timeout:30];
    way(around:{radius},{lat},{lon})["highway"];
    out tags center 10;
    """
    r = requests.post(OVERPASS, data={"data": q}, timeout=15)
    r.raise_for_status()
    data = r.json().get("elements", [])
    if not data:
        return None

    # Prefer the first way that has a speed limit; else the first way.
    def parse(el):
        tags = el.get("tags", {})
        name = tags.get("name")
        hwy  = tags.get("highway")
        ms   = tags.get("maxspeed")  # may be '50', '30 mph', '80 km/h', or missing

        # Normalize maxspeed a tiny bit (very naive)
        speed = None
        if ms and ms.lower() not in ("none", "signals"):
            m = re.search(r"(\d+)", ms)
            if m:
                val = int(m.group(1))
                unit = "mph" if "mph" in ms.lower() else "km/h"
                speed = f"{val} {unit}"
        return {"name": name, "type": hwy, "limit": speed}

    # try to find one with maxspeed first
    with_speed = [el for el in data if "maxspeed" in el.get("tags", {})]
    chosen = (with_speed or data)[0]
    return parse(chosen)

if __name__ == "__main__":
    result = nearest_road(51.412693, -0.360846)
    print(result)