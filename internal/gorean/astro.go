package gorean

import (
	"math"
	"time"
)

const jdUnixEpoch = 2440587.5

// equinoxTerms are the periodic terms (A, B, C) of Meeus, "Astronomical
// Algorithms", table 27.C: sum of A*cos(B + C*T), with B and C in degrees.
var equinoxTerms = [...][3]float64{
	{485, 324.96, 1934.136}, {203, 337.23, 32964.467}, {199, 342.08, 20.186},
	{182, 27.85, 445267.112}, {156, 73.14, 45036.886}, {136, 171.52, 22518.443},
	{77, 222.54, 65928.934}, {74, 296.72, 3034.906}, {70, 243.58, 9037.513},
	{58, 119.81, 33718.147}, {52, 297.17, 150.678}, {50, 21.02, 2281.226},
	{45, 247.54, 29929.562}, {44, 325.15, 31555.956}, {29, 60.93, 4443.417},
	{18, 155.12, 67555.328}, {17, 288.79, 4562.452}, {16, 198.04, 62894.029},
	{14, 199.76, 31436.921}, {12, 95.39, 14577.848}, {12, 287.11, 31931.756},
	{12, 320.81, 34777.259}, {9, 227.73, 1222.114}, {8, 15.45, 16859.074},
}

func rad(deg float64) float64 { return deg * math.Pi / 180 }

// MarchEquinox returns the instant of the March equinox of an Earth year,
// accurate to about a minute for the present era.
func MarchEquinox(year int) time.Time {
	y := (float64(year) - 2000) / 1000
	jde0 := 2451623.80984 + y*(365242.37404+y*(0.05169+y*(-0.00411-y*0.00057)))
	t := (jde0 - 2451545.0) / 36525
	w := rad(35999.373*t - 2.47)
	lambda := 1 + 0.0334*math.Cos(w) + 0.0007*math.Cos(2*w)
	var s float64
	for _, c := range equinoxTerms {
		s += c[0] * math.Cos(rad(c[1]+c[2]*t))
	}
	jde := jde0 + 0.00001*s/lambda
	// Terrestrial Time runs about 69 s ahead of UTC in the 2020s.
	sec := (jde-jdUnixEpoch)*86400 - 69
	return time.Unix(int64(math.Round(sec)), 0).UTC()
}

// EquationOfTime returns apparent minus mean solar time (Meeus ch. 28,
// Smart's formula), accurate to a few seconds.
func EquationOfTime(t time.Time) time.Duration {
	jd := float64(t.Unix())/86400 + jdUnixEpoch
	c := (jd - 2451545.0) / 36525
	l0 := rad(math.Mod(280.46646+c*(36000.76983+c*0.0003032), 360))
	m := rad(math.Mod(357.52911+c*(35999.05029-c*0.0001537), 360))
	e := 0.016708634 - c*(0.000042037+c*0.0000001267)
	eps := rad(23.4392911 - 0.0130042*c)
	y := math.Pow(math.Tan(eps/2), 2)
	eot := y*math.Sin(2*l0) - 2*e*math.Sin(m) + 4*e*y*math.Sin(m)*math.Cos(2*l0) -
		0.5*y*y*math.Sin(4*l0) - 1.25*e*e*math.Sin(2*m)
	return time.Duration(eot * 86400 / (2 * math.Pi) * float64(time.Second))
}
