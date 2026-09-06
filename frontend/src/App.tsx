import { Navigate, Route, Routes } from "react-router";
import { AuthProvider, useAuth } from "@/lib/auth";
import { AppShell, RequirePermission } from "@/layout/AppShell";
import { LoginScreen } from "@/features/auth/LoginScreen";
import { DashboardScreen } from "@/features/dashboard/DashboardScreen";
import { CustomersScreen } from "@/features/customers/CustomersScreen";
import { ProductsScreen } from "@/features/products/ProductsScreen";
import { SalesScreen } from "@/features/sales/SalesScreen";
import { PurchasingScreen } from "@/features/purchasing/PurchasingScreen";
import { LicensesScreen } from "@/features/licensing/LicensesScreen";
import { ProductImportScreen, WeighingImportScreen } from "@/features/imports/ImportUploader";
import { ResourceScreen } from "@/features/resources/ResourceScreen";
import { resourceConfigs } from "@/features/resources/registry";
import { EmptyState } from "@/components/ui";

function Gate({ children }: { children: React.ReactNode }) {
  const { user, loading } = useAuth();
  if (loading) return null;
  if (!user) return <Navigate to="/login" replace />;
  return <AppShell>{children}</AppShell>;
}

function resourceRoute(id: string) {
  const config = resourceConfigs[id];
  if (!config) return <EmptyState title="Unknown module" />;
  return (
    <Gate>
      <RequirePermission permission={config.permission}>
        <ResourceScreen config={config} />
      </RequirePermission>
    </Gate>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <Routes>
        <Route path="/login" element={<LoginScreen />} />
        <Route
          path="/"
          element={
            <Gate>
              <RequirePermission>
                <DashboardScreen />
              </RequirePermission>
            </Gate>
          }
        />

        {/* Bespoke module screens */}
        <Route
          path="/customers"
          element={
            <Gate>
              <RequirePermission permission="customers:read">
                <CustomersScreen />
              </RequirePermission>
            </Gate>
          }
        />
        <Route
          path="/products"
          element={
            <Gate>
              <RequirePermission permission="products:read">
                <ProductsScreen />
              </RequirePermission>
            </Gate>
          }
        />
        <Route
          path="/sales"
          element={
            <Gate>
              <RequirePermission permission="sales:read">
                <SalesScreen />
              </RequirePermission>
            </Gate>
          }
        />
        <Route
          path="/purchasing"
          element={
            <Gate>
              <RequirePermission permission="purchase-orders:read">
                <PurchasingScreen />
              </RequirePermission>
            </Gate>
          }
        />
        <Route
          path="/licenses"
          element={
            <Gate>
              <RequirePermission permission="licenses:read">
                <LicensesScreen />
              </RequirePermission>
            </Gate>
          }
        />
        <Route
          path="/imports/product"
          element={
            <Gate>
              <ProductImportScreen />
            </Gate>
          }
        />
        <Route
          path="/imports/weighing"
          element={
            <Gate>
              <WeighingImportScreen />
            </Gate>
          }
        />

        {/* Framework-generated module screens */}
        {Object.keys(resourceConfigs).map((id) => (
          <Route key={id} path={`/${id}`} element={resourceRoute(id)} />
        ))}

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </AuthProvider>
  );
}
