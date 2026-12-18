// Defined outside the hook so it is the same object on every render.
const MOCK_BRANCH = {
  name: 'New York Midtown',
  address: '245 W 44th St, New York, NY 10036',
  countryCode: 'US',
  cityId: 1,
}

import { useState, useEffect } from 'react';

export default function useGetBranch(branchId) {
  const [branch, setBranch] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    async function fetchBranch() {
      try {
        setLoading(true);

        // TODO: uncomment + delete bottom when backend is up
        // const result = branchId
        //   ? await loadBranch(branchId)
        //   : null;
        const result = branchId ? MOCK_BRANCH : null

        setBranch(result);
      } catch (err) {
        setError(err);
      } finally {
        setLoading(false);
      }
    }

    fetchBranch();
  }, [branchId]);

  return { branch, loading, error };
}
