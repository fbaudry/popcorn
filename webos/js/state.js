(function (root) {
  var PAGE_SIZE = 120;

  function createLiveState() {
    var value = {
      categories: [],
      channels: [],
      selectedCategoryId: "",
      search: "",
      visibleLimit: PAGE_SIZE,
      loading: false,
      error: "",
      notice: ""
    };

    function filteredChannels() {
      var query = value.search.toLocaleLowerCase();
      return value.channels.filter(function (channel) {
        var categoryMatches = !value.selectedCategoryId ||
          String(channel.categoryId) === value.selectedCategoryId;
        var searchMatches = !query ||
          String(channel.name || "").toLocaleLowerCase().indexOf(query) !== -1;
        return categoryMatches && searchMatches;
      });
    }

    return {
      setCatalog: function (catalog) {
        value.categories = (catalog && catalog.categories || []).slice();
        value.channels = (catalog && catalog.channels || []).slice();
        value.visibleLimit = PAGE_SIZE;
      },
      selectCategory: function (id) {
        value.selectedCategoryId = id ? String(id) : "";
        value.visibleLimit = PAGE_SIZE;
      },
      setSearch: function (query) {
        value.search = String(query || "");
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
          search: value.search,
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
