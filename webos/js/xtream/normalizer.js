(function (root) {
  function text(value) {
    if (value === undefined || value === null) return "";
    return String(value).trim();
  }

  function normalizeLiveCategories(input) {
    return (Array.isArray(input) ? input : []).map(function (dto) {
      return {
        id: text(dto && (dto.category_id !== undefined ? dto.category_id : dto.id)),
        name: text(dto && (dto.category_name !== undefined ? dto.category_name : dto.name))
      };
    }).filter(function (category) {
      return category.id && category.name;
    });
  }

  function normalizeLiveChannels(input) {
    return (Array.isArray(input) ? input : []).map(function (dto) {
      var streamId = Number(dto && (dto.stream_id !== undefined ? dto.stream_id : dto.streamId));
      var icon = text(dto && (dto.stream_icon !== undefined ? dto.stream_icon : dto.streamIcon));
      return {
        streamId: streamId,
        name: text(dto && dto.name),
        categoryId: text(dto && (dto.category_id !== undefined ? dto.category_id : dto.categoryId)),
        streamIcon: icon || null
      };
    }).filter(function (channel) {
      return isFinite(channel.streamId) && channel.streamId > 0 && channel.name;
    });
  }

  var api = {
    normalizeLiveCategories: normalizeLiveCategories,
    normalizeLiveChannels: normalizeLiveChannels
  };
  root.PopcornXtreamNormalizer = api;
  if (typeof module !== "undefined") module.exports = api;
})(
  typeof window !== "undefined" ? window :
  typeof globalThis !== "undefined" ? globalThis :
  typeof global !== "undefined" ? global :
  this
);
