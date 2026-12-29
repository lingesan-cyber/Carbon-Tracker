INSERT INTO emission_factors (category, activity_type, unit, kg_co2e_per_unit, is_active)
VALUES
    ('TRANSPORTATION', 'petrol_car', 'km', 0.192000, TRUE),
    ('TRANSPORTATION', 'diesel_car', 'km', 0.171000, TRUE),
    ('TRANSPORTATION', 'electric_car', 'km', 0.053000, TRUE),
    ('TRANSPORTATION', 'bus_ride', 'km', 0.089000, TRUE),
    ('TRANSPORTATION', 'train_ride', 'km', 0.041000, TRUE),
    ('TRANSPORTATION', 'subway', 'km', 0.035000, TRUE),
    ('TRANSPORTATION', 'flight_short', 'km', 0.255000, TRUE),
    ('TRANSPORTATION', 'flight_long', 'km', 0.150000, TRUE),
    ('TRANSPORTATION', 'bicycle', 'km', 0.000000, TRUE),
    ('ENERGY', 'grid_electricity', 'kWh', 0.385000, TRUE),
    ('ENERGY', 'natural_gas', 'm3', 2.030000, TRUE),
    ('ENERGY', 'heating_oil', 'Liters', 2.540000, TRUE),
    ('ENERGY', 'solar_power', 'kWh', 0.015000, TRUE),
    ('FOOD', 'beef_meal', 'meals', 6.500000, TRUE),
    ('FOOD', 'pork_meal', 'meals', 2.200000, TRUE),
    ('FOOD', 'fish_meal', 'meals', 1.800000, TRUE),
    ('FOOD', 'vegetarian_meal', 'meals', 1.200000, TRUE),
    ('FOOD', 'vegan_meal', 'meals', 0.650000, TRUE),
    ('FOOD', 'dairy_milk', 'Liters', 1.300000, TRUE),
    ('WASTE', 'landfill_waste', 'kg', 0.580000, TRUE),
    ('WASTE', 'recycled_plastic', 'kg', 0.000000, TRUE),
    ('WASTE', 'food_compost', 'kg', 0.050000, TRUE),
    ('SHOPPING', 'clothing_item', 'items', 8.500000, TRUE),
    ('SHOPPING', 'smartphone', 'items', 65.000000, TRUE),
    ('SHOPPING', 'parcel_delivery', 'deliveries', 1.450000, TRUE)
ON CONFLICT (category, activity_type, unit) DO NOTHING;

INSERT INTO badges (name, description, icon, criteria_type, criteria_value, is_active)
VALUES
    ('First Step', 'Log your first carbon activity.', 'seedling', 'TOTAL_ACTIVITIES', 1.0000, TRUE),
    ('Green Routine', 'Log five carbon activities.', 'repeat', 'TOTAL_ACTIVITIES', 5.0000, TRUE),
    ('Impact Tracker', 'Record at least 10 kg of tracked emissions.', 'chart', 'TOTAL_EMISSIONS', 10.0000, TRUE),
    ('Low Carbon Start', 'Keep tracked emissions at or below 1 kg.', 'leaf', 'LOW_EMISSIONS', 1.0000, TRUE)
ON CONFLICT (name) DO NOTHING;
