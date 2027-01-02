(function (root) {
  var PAGE_SIZE = 120;

  function createLiveState(isFavorite) {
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
        if (value.selectedCategoryId === "@favorites" && isFavorite) return isFavorite(channel);
        return !value.selectedCategoryId ||
          channel.categoryIds && channel.categoryIds.indexOf(value.selectedCategoryId) !== -1 ||
          String(channel.categoryId) === value.selectedCategoryId;
      });
    }

    return {
      setCatalog: function (catalog, keepSelection) {
        value.categories = (catalog && catalog.categories || []).slice();
        value.channels = (catalog && catalog.channels || []).slice();
        if (
          value.selectedCategoryId && value.selectedCategoryId !== "@favorites" &&
          !value.categories.some(function (category) {
            return String(category.id) === value.selectedCategoryId;
          })
        ) {
          value.selectedCategoryId = "";
        }
        if (!keepSelection) value.visibleLimit = PAGE_SIZE;
      },
      selectedCategory: function () { return value.selectedCategoryId; },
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
