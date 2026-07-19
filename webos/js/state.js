(function (root) {
  var PAGE_SIZE = 120;

  function createLiveState() {
    var value = {
      categories: [],
      channels: [],
      selectedCategoryId: "",
      visibleLimit: PAGE_SIZE,
      loading: false,
      error: "",
      notice: ""
    };

    function filteredChannels() {
      return value.channels.filter(function (channel) {
        return !value.selectedCategoryId ||
          String(channel.categoryId) === value.selectedCategoryId;
      });
    }

    return {
      setCatalog: function (catalog) {
        value.categories = (catalog && catalog.categories || []).slice();
        value.channels = (catalog && catalog.channels || []).slice();
        if (
          value.selectedCategoryId &&
          !value.categories.some(function (category) {
            return String(category.id) === value.selectedCategoryId;
          })
        ) {
          value.selectedCategoryId = "";
        }
        value.visibleLimit = PAGE_SIZE;
      },
      selectCategory: function (id) {
        value.selectedCategoryId = id ? String(id) : "";
        value.visibleLimit = PAGE_SIZE;
      },
      showMore: function () {
        value.visibleLimit += PAGE_SIZE;
      },
      setLoading: function (loading) { value.loading = !!loading; },
      setError: function (message) { value.error = String(message || ""); },
      setNotice: function (message) { value.notice = String(message || ""); },
      visibleChannels: function () {
        return filteredChannels().slice(0, value.visibleLimit);
      },
      snapshot: function () {
        var filtered = filteredChannels();
        return {
          categories: value.categories.slice(),
          channels: value.channels.slice(),
          selectedCategoryId: value.selectedCategoryId,
          visibleLimit: value.visibleLimit,
          totalFiltered: filtered.length,
          hasMore: filtered.length > value.visibleLimit,
          loading: value.loading,
          error: value.error,
          notice: value.notice
        };
      }
    };
  }

  var api = { PAGE_SIZE: PAGE_SIZE, createLiveState: createLiveState };
  root.PopcornState = api;
  if (typeof module !== "undefined") module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
