export const CATEGORIES = {
  TRANSPORTATION: {
    id: 'TRANSPORTATION',
    label: 'Transportation',
    color: '#059669', // Emerald 600
    bgColor: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    icon: 'Car',
    description: 'Road travel, public transit, flights, and commutes'
  },
  ENERGY: {
    id: 'ENERGY',
    label: 'Home Energy',
    color: '#0284c7', // Sky 600
    bgColor: 'bg-sky-50 text-sky-700 border-sky-200',
    icon: 'Zap',
    description: 'Household electricity, heating gas, and fuels'
  },
  FOOD: {
    id: 'FOOD',
    label: 'Food & Diet',
    color: '#d97706', // Amber 600
    bgColor: 'bg-amber-50 text-amber-700 border-amber-200',
    icon: 'Utensils',
    description: 'Meals, meat consumption, dairy, and groceries'
  },
  WASTE: {
    id: 'WASTE',
    label: 'Waste & Recycling',
    color: '#7c3aed', // Purple 600
    bgColor: 'bg-purple-50 text-purple-700 border-purple-200',
    icon: 'Trash2',
    description: 'Landfill refuse, plastic packaging, and composting'
  },
  SHOPPING: {
    id: 'SHOPPING',
    label: 'Goods & Services',
    color: '#db2777', // Pink 600
    bgColor: 'bg-pink-50 text-pink-700 border-pink-200',
    icon: 'ShoppingBag',
    description: 'Clothing, gadgets, parcels, and consumer goods'
  }
};

export const ACTIVITY_TYPES = [
  // Transportation
  { id: 'petrol_car', category: 'TRANSPORTATION', name: 'Petrol / Gasoline Car', unit: 'km', factor: 0.192, tip: 'Average internal combustion passenger car.' },
  { id: 'diesel_car', category: 'TRANSPORTATION', name: 'Diesel Car', unit: 'km', factor: 0.171, tip: 'Modern Euro-6 diesel passenger car.' },
  { id: 'electric_car', category: 'TRANSPORTATION', name: 'Electric Vehicle (EV)', unit: 'km', factor: 0.053, tip: 'Based on average national grid electricity mix.' },
  { id: 'bus_ride', category: 'TRANSPORTATION', name: 'Public Bus', unit: 'km', factor: 0.089, tip: 'Per passenger kilometer.' },
  { id: 'train_ride', category: 'TRANSPORTATION', name: 'Train / Rail Transit', unit: 'km', factor: 0.041, tip: 'Intercity or commuter electric rail.' },
  { id: 'subway', category: 'TRANSPORTATION', name: 'Subway / Metro', unit: 'km', factor: 0.035, tip: 'High-density urban electric transit.' },
  { id: 'flight_short', category: 'TRANSPORTATION', name: 'Domestic / Short Flight (<1000km)', unit: 'km', factor: 0.255, tip: 'High altitude radiative forcing included.' },
  { id: 'flight_long', category: 'TRANSPORTATION', name: 'Long-haul Flight (>1000km)', unit: 'km', factor: 0.150, tip: 'Economy class per passenger km.' },
  { id: 'bicycle', category: 'TRANSPORTATION', name: 'Bicycle / Walking', unit: 'km', factor: 0.000, tip: 'Zero direct carbon emissions!' },

  // Energy
  { id: 'grid_electricity', category: 'ENERGY', name: 'Grid Electricity', unit: 'kWh', factor: 0.385, tip: 'Average grid emission intensity.' },
  { id: 'heating_oil', category: 'ENERGY', name: 'Heating Oil', unit: 'Liters', factor: 2.540, tip: 'Residential boiler kerosene/oil.' },
  { id: 'solar_power', category: 'ENERGY', name: 'Rooftop Solar Generated', unit: 'kWh', factor: 0.015, tip: 'Lifecycle manufacturing offset.' },

  // Food
  { id: 'beef_meal', category: 'FOOD', name: 'Beef / Lamb Meal', unit: 'meals', factor: 6.500, tip: 'Highest carbon footprint meat source.' },
  { id: 'pork_meal', category: 'FOOD', name: 'Pork / Poultry Meal', unit: 'meals', factor: 2.200, tip: 'White meat portion.' },
  { id: 'fish_meal', category: 'FOOD', name: 'Fish / Seafood Meal', unit: 'meals', factor: 1.800, tip: 'Sustainably caught or farmed fish.' },
  { id: 'vegetarian_meal', category: 'FOOD', name: 'Vegetarian Meal', unit: 'meals', factor: 1.200, tip: 'Includes dairy and eggs.' },
  { id: 'vegan_meal', category: 'FOOD', name: 'Plant-Based / Vegan Meal', unit: 'meals', factor: 0.650, tip: 'Lowest dietary emissions footprint.' },
  { id: 'dairy_milk', category: 'FOOD', name: 'Cow Milk / Dairy', unit: 'Liters', factor: 1.300, tip: 'Pasteurized whole milk.' },

  // Waste
  { id: 'landfill_waste', category: 'WASTE', name: 'Landfill / Mixed Garbage', unit: 'kg', factor: 0.580, tip: 'Anaerobic decomposition methane release.' },
  { id: 'recycled_plastic', category: 'WASTE', name: 'Recycled Plastic / Metal', unit: 'kg', factor: 0.000, tip: 'Tracked as zero direct emissions.' },
  { id: 'food_compost', category: 'WASTE', name: 'Organic Waste Composted', unit: 'kg', factor: 0.050, tip: 'Aerobic composting emissions.' },

  // Shopping
  { id: 'clothing_item', category: 'SHOPPING', name: 'New Fast-Fashion Garment', unit: 'items', factor: 8.500, tip: 'Average cotton/polyester apparel item.' },
  { id: 'smartphone', category: 'SHOPPING', name: 'New Smartphone / Tablet', unit: 'items', factor: 65.000, tip: 'Supply chain extraction and assembly.' },
  { id: 'parcel_delivery', category: 'SHOPPING', name: 'E-commerce Standard Delivery', unit: 'deliveries', factor: 1.450, tip: 'Last-mile van logistics.' }
];

export const GOAL_PERIODS = [
  { value: 'WEEKLY', label: 'Weekly Target' },
  { value: 'MONTHLY', label: 'Monthly Target' },
  { value: 'YEARLY', label: 'Annual Milestone' }
];

export const BADGE_TIERS = {
  BRONZE: { label: 'Bronze', color: 'from-amber-600 to-amber-700', border: 'border-amber-400', badgeColor: 'bg-amber-100 text-amber-800' },
  SILVER: { label: 'Silver', color: 'from-slate-400 to-slate-500', border: 'border-slate-300', badgeColor: 'bg-slate-100 text-slate-800' },
  GOLD: { label: 'Gold', color: 'from-yellow-400 to-amber-500', border: 'border-yellow-400', badgeColor: 'bg-yellow-100 text-yellow-800' },
  PLATINUM: { label: 'Platinum', color: 'from-emerald-400 to-teal-600', border: 'border-emerald-300', badgeColor: 'bg-emerald-100 text-emerald-800' }
};
