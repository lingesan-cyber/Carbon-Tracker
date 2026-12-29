# Carbon Tracker — Environmental Footprint Dashboard

A modern, responsive, environmental web application built with **React**, **Vite**, and **Tailwind CSS** featuring dark green sustainability aesthetics, interactive **Recharts** visualizations, and clean **Axios** API integration ready for a **Spring Boot** backend at `http://localhost:8080/api`.

---

## 🌿 Key Features

### 1. Authentication
* **Login & Registration Pages** with modern eco-hero styling.
* Quick **"Fill Demo"** button for immediate one-click testing.
* **JWT Storage**: Tokens stored in localStorage and automatically attached as `Authorization: Bearer <token>` on all requests.
* **Smart Backend Fallback**: Gracefully operates with offline mock data if the Spring Boot server is booting or unavailable, and immediately switches to real API responses when online.
* **401 Unauthorized Interceptor**: Automatic logout and session reset.

### 2. Dashboard
* **Primary CO₂ Metrics**:
  * Total CO₂ Emissions
  * Daily Emissions (today's footprint)
  * Weekly Emissions (past 7 days)
  * Monthly Emissions with baseline reduction percentage
* **Visual Charts (Recharts)**:
  * **Weekly Emissions Trend**: Interactive area chart with daily target threshold line.
  * **6-Month History Comparison**: Actual emissions vs. monthly baseline cap.
  * **Emissions by Category**: Interactive Donut chart displaying breakdown across Transportation, Energy, Food, Waste, and Shopping.
* **Environmental Impact Equivalencies**:
  * Mature trees needed to absorb emissions
  * Car kilometers equivalent
  * Smartphone full charges
  * Liters of gasoline burned
* **Personal Net-Zero Milestone**: Animated progress tracking toward 2026 targets.
* **Recent Activity Feed** and fast feature shortcuts.

### 3. Activity Tracking
* **Live CO₂ Emission Calculator**: Calculates emissions in real time based on activity type, quantity, and verified emission factors.
* **Multi-Domain Categories**:
  * **Transportation**: Petrol car, diesel car, electric car, bus, subway, train, flights, cycling.
  * **Home Energy**: Grid electricity (kWh), natural gas (m³), heating oil, solar array generation.
  * **Food & Diet**: Beef meal, poultry, fish, vegetarian, plant-based vegan meal, dairy.
  * **Waste & Recycling**: Landfill refuse, recycling (net carbon negative offset!), composting.
  * **Goods & Services**: Apparel, smartphones, e-commerce deliveries.
* **Interactive Table & Mobile Cards**: Search by keyword, filter by category, sort by date or carbon volume.
* **CRUD Capabilities**: Add, edit, and delete activities.

### 4. Reduction Goals
* Create custom carbon ceilings with target date and category focus.
* Visual animated progress bars showing current emissions vs. maximum allowable budget.
* Completion statuses: **In Progress** vs. **Achieved**.

### 5. Badges & Achievements
* Showcase of earned and locked environmental distinctions (Bronze, Silver, Gold, Platinum).
* Dynamic criteria synced with user actions (e.g., *7-Day Eco Streak*, *Public Transit Champion*, *Plant Powered Hero*, *Recycling Maestro*).
* Visual progress bars toward unlocking next tiers.

### 6. User Profile
* User details, sustainability avatar, member tenure, and Eco Score.
* Edit profile information and update baseline emission targets.
* Password update form.
* National carbon footprint benchmark comparison.
* Logout with confirmation.

---

## 🛠️ Technology Stack

| Technology | Purpose |
| :--- | :--- |
| **React 19** | Modern UI component framework |
| **Vite** | Fast development server and build tool |
| **Tailwind CSS v3** | Responsive utility-first styling with dark green palette |
| **React Router DOM v7** | Client-side routing and protected routes |
| **Axios** | HTTP client with JWT interceptors |
| **Recharts** | Interactive SVG charts (Area, Bar, Pie / Donut) |
| **Lucide React** | Modern icons |

---

## 📂 Project Architecture

```
frontend/
├── src/
│   ├── components/
│   │   ├── common/         # Card, StatCard, Button, Modal, ProgressBar, Badge
│   │   ├── layout/         # Sidebar, Navbar, Layout, ProtectedRoute
│   │   ├── dashboard/      # EmissionsChart, CategoryPieChart, EcoProgress, RecentActivitiesList
│   │   ├── activities/     # ActivityFormModal, ActivityTable, ActivityFilters
│   │   ├── goals/          # GoalCard, CreateGoalModal
│   │   ├── badges/         # BadgeCard
│   │   └── profile/        # ProfileDetails, EditProfileForm, SecurityForm
│   ├── context/
│   │   ├── AuthContext.jsx         # User auth, token & session management
│   │   └── NotificationContext.jsx # Modern toast notification system
│   ├── pages/
│   │   ├── LoginPage.jsx
│   │   ├── RegisterPage.jsx
│   │   ├── DashboardPage.jsx
│   │   ├── ActivityTrackingPage.jsx
│   │   ├── GoalsPage.jsx
│   │   ├── BadgesPage.jsx
│   │   ├── ProfilePage.jsx
│   │   └── NotFoundPage.jsx
│   ├── services/
│   │   ├── api.js              # Axios instance, baseURL & JWT interceptor
│   │   ├── authService.js      # Login & register (Spring Boot POST /auth/*)
│   │   ├── activityService.js  # CRUD activities
│   │   ├── goalService.js      # CRUD goals
│   │   ├── badgeService.js     # Badges & progress sync
│   │   ├── dashboardService.js # Aggregated metrics & chart data
│   │   ├── userService.js      # Profile & security management
│   │   └── mockData.js         # Realistic seed data and localStorage persistence
│   ├── utils/
│   │   ├── constants.js        # Categories, activity types & emission factors
│   │   └── emissionCalculator.js # Scientific calculations & helpers
│   ├── App.jsx                 # Routing configuration
│   ├── index.css               # Tailwind CSS directives & custom styles
│   └── main.jsx
├── tailwind.config.js
├── vite.config.js
└── package.json
```

---

## 🚀 Running the Application

### 1. Install dependencies (already installed)
```bash
npm install
```

### 2. Start the development server
```bash
npm run dev
```

The application will run at:
👉 **`http://localhost:5173`**

### 3. Demo Credentials
If your Spring Boot backend is not currently running, you can test the full application immediately:
* **Email:** `alex.rivera@ecotrack.org`
* **Password:** `Sustainability2026!`
*(Or click the **"Fill Demo"** button on the login screen)*

---

## 🔌 Spring Boot Backend Integration

The frontend connects to the Spring Boot REST API at:
* **Base URL:** `http://localhost:8080/api`

### Expected Endpoints:
* `POST /api/auth/register` — Body: `{ name, email, password }`
* `POST /api/auth/login` — Body: `{ email, password }` -> Returns `{ token, user }`
* `GET /api/activities` — Returns array of activities
* `POST /api/activities` — Create an activity
* `PUT /api/activities/{id}` — Update an activity
* `DELETE /api/activities/{id}` — Delete an activity
* `GET /api/dashboard/summary` — Overview metrics
* `GET /api/goals` — List reduction goals
* `POST /api/goals` — Create a goal
* `PUT /api/goals/{id}` — Update goal status
* `DELETE /api/goals/{id}` — Remove goal
* `GET /api/badges` — List achievement badges
* `GET /api/user/profile` — User profile details
* `PUT /api/user/profile` — Update profile
* `PUT /api/user/password` — Update password
