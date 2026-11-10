"""Read-only provider contract checks; makes 51 live requests. Run explicitly."""
import concurrent.futures
import json
import re
import urllib.parse
import urllib.request

BASE = "https://www.hamrah-mechanic.com"
SCRIPT = re.compile(r'<script[^>]*id=["\']__NEXT_DATA__["\'][^>]*>(.*?)</script>', re.S)


def page(path):
    request = urllib.request.Request(BASE + path, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(request, timeout=35) as response:
        raw = response.read(2_000_001)
        if len(raw) > 2_000_000:
            raise ValueError("response too large")
    match = SCRIPT.search(raw.decode("utf-8"))
    if not match:
        raise ValueError("missing Next.js data")
    return json.loads(match.group(1))["props"]["pageProps"]


def check(case):
    index, car = case
    mileage = (index + 1) * 1000
    condition = ("bodycondition", "Hood") if index % 2 == 0 else ("replacedparts", "Trunk")
    params = urllib.parse.urlencode({"kilometer": mileage, "clr": "ColorWhite", condition[0]: condition[1]})
    brand = urllib.parse.quote(car["brandEnglishName"], safe="")
    model = urllib.parse.quote(car["modelEnglishName"], safe="")
    path = f"/carprice/{brand}/{model}/{car['carYear']}/{car['carTypeId']}/?{params}"
    try:
        result = page(path)
        price = result["price"]
        field = "coloredBodyTypes" if index % 2 == 0 else "changedBodyTypes"
        valid = (str(result["typeId"]) == str(car["carTypeId"])
                 and str(result["kilometer"]) == str(mileage)
                 and condition[1] in result[field]
                 and price["carModelId"] == car["carModelId"]
                 and price["year"] == car["carYear"]
                 and 0 < price["priceDown"] <= price["priceUp"])
        return index, car["modelName"], "PASS" if valid else "FAIL", "" if valid else "mismatched response"
    except Exception as error:
        return index, car["modelName"], "ERROR", type(error).__name__ + ": " + str(error)


if __name__ == "__main__":
    data = page("/carprice/")
    candidates = [car for group in data["brandPricesList"] for car in group["carPriceOnBrandDetails"]]
    unique = {}
    for car in candidates:
        unique.setdefault(car["carModelId"], car)
    cases = list(unique.values())[:50]
    if len(cases) != 50:
        raise SystemExit(f"Only {len(cases)} distinct models available")
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as executor:
        results = list(executor.map(check, enumerate(cases)))
    for index, name, status, detail in results:
        print(f"{index + 1:02}: {name}: {status} {detail}")
    passed = sum(row[2] == "PASS" for row in results)
    print(f"Provider cases passed: {passed}/{len(results)}")
    if passed != len(results):
        raise SystemExit(1)
